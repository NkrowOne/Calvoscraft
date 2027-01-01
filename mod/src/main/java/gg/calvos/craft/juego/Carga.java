package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Plano;
import it.unimi.dsi.fastutil.ints.IntList;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * El globo de carga: cada cierto tiempo aterriza uno en el mundo salvaje, cerca de la ciudad, con guardias y un cofre para quien los venza.
 * Son bloques normales (los dibuja herramientas/generar_globo_carga.py) y solo ocupan sitio libre. Lo que había queda apuntado en
 * world/calvoscraft/globo.json antes de colocarlo, para dejar el terreno como estaba aunque el servidor se corte.
 */
public final class Carga {
	static final String ETIQUETA = "cc_carga";
	private static final String MOTIVO = "Globo de carga";
	private static final int SEGUNDO = 20, MINUTO = 60 * SEGUNDO;
	/** Para probarlo sin esperar: los minutos de {@link #MARGEN}. Con esto puesto, los de {@link #cada} pasan a ser segundos. */
	private static final Integer PRUEBA = Integer.getInteger("calvoscraft.globo");
	/** Lo que tiene que llevar alguien conectado para que salga uno, también después de un reinicio. */
	private static final int MARGEN = (PRUEBA == null ? 12 : PRUEBA) * MINUTO;
	private static final int ESTANCIA = 25 * MINUTO;
	/** Lo que tarda en irse una vez abierto el cofre. */
	private static final int RECOGIDA = 2 * MINUTO;
	private static final int OTRO_INTENTO = 5 * MINUTO;
	private static final int INTENTOS = 60;
	/** Para quien ayuda a vencer a los guardias, una vez al día y aparte del máximo de los juegos. */
	static final int PREMIO = 300;
	/** Para quien abre el cofre o ha peleado, las demás veces. */
	private static final int MONEDAS = 100;
	/** Cuánto daño hay que haberles hecho, entre todos ellos, para el premio. Con vencer a uno también basta. */
	private static final float AYUDA = 15;
	private static final int GUARDIAS = 4;
	/** Los puntos que se miran alrededor de la cesta. */
	private static final int RONDA = 16;
	/** Distancia al centro de la ciudad, medida como {@link Plano#radio}. */
	static final int CERCA = Plano.MEZCLA + 10, LEJOS = CERCA + 230;
	/** Donde alguien ha pasado más rato que este puede haber una casa. */
	static final long HABITADO = 20 * MINUTO;
	/** Lo que ocupa: la cesta, por abajo, y la tela, por arriba. */
	private static final int CESTA = 3, TELA = 8, BOCA = 9, ALTO = 25;
	/** Lo que sube a la vista antes de perderse entre las nubes, y cada cuántos tics lo hace. */
	private static final int SUBIDA = 30, PASO = 4;
	private static final int PONER = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final ResourceKey<LootTable> BOTIN = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "globo_carga"));
	private static final String[] RUMBOS = {"norte", "nordeste", "este", "sudeste", "sur", "sudoeste", "oeste", "noroeste"};
	private static final Gson GSON = new Gson();

	/** Lo que se guarda en el disco. @param antes lo que no era aire, por posición */
	private record Huella(int x, int y, int z, Map<String, String> antes) {
	}

	private static Path archivo;
	private static Map<BlockPos, BlockState> dibujo;
	/** El centro del suelo de la cesta, o null si no hay ninguno. */
	private static BlockPos sitio;
	private static Map<BlockPos, BlockState> antes = Map.of();
	/** Lo que le queda posado; si no hay ninguno, lo que queda de {@link #MARGEN}. */
	private static int falta;
	private static boolean ocupado, abierto;
	/** Cuánto ha subido, o -1 si está posado. */
	private static int sube = -1;
	private static final List<Entity> SOBRAN = new ArrayList<>();
	/** Quienes han herido a algún guardia del que está ahora, y cuánto daño les han hecho. */
	private static final Map<UUID, Float> PELEAN = new HashMap<>();
	/** Quienes han pedido el camino al que está ahora. */
	private static final Set<UUID> VAN = new HashSet<>();

	private Carga() {
	}

	public static void registrar() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
			if (dano > 0 && fuente.getEntity() instanceof ServerPlayer j && victima.entityTags().contains(ETIQUETA)) {
				PELEAN.merge(j.getUUID(), dano, Float::sum);
			}
		});
		// El golpe que lo vence no pasa por AFTER_DAMAGE.
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			if (fuente.getEntity() instanceof ServerPlayer j && victima.entityTags().contains(ETIQUETA)) {
				PELEAN.merge(j.getUUID(), AYUDA, Float::sum);
			}
		});
		// Los guardias que quedaron en una zona sin cargar cuando se fue el globo.
		ServerEntityEvents.ENTITY_LOAD.register((e, nivel) -> {
			if (e.entityTags().contains(ETIQUETA) && (sitio == null || e.blockPosition().distSqr(sitio) > 80 * 80)) {
				SOBRAN.add(e);
			}
		});
		// Quitar una mientras el juego recorre las del chunk detiene el servidor.
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			SOBRAN.forEach(Entity::discard);
			SOBRAN.clear();
		});
		UseBlockCallback.EVENT.register((j, nivel, mano, golpe) -> {
			// Lo que no es del globo, como la tumba de quien cae a su lado, se usa como siempre.
			if (!(j instanceof ServerPlayer sp) || !protege(nivel, golpe.getBlockPos()) || !dibujo.containsKey(golpe.getBlockPos().subtract(sitio)) || Proteccion.libre(j)) {
				return InteractionResult.PASS;
			}
			boolean pasa = !ocupado && golpe.getBlockPos().equals(sitio.above()) && tocar(sp, mano);
			if (!pasa) {
				sp.containerMenu.sendAllDataToRemote();
			}
			return pasa ? InteractionResult.PASS : InteractionResult.FAIL;
		});
	}

	/** Al arrancar: si quedó uno de la sesión anterior, se retira. */
	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/globo.json");
		sitio = null;
		ocupado = abierto = false;
		sube = -1;
		falta = MARGEN;
		dibujo = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : Boceto.json("globo_carga.json").entrySet()) {
			BlockState b = estado(e.getKey());
			int[] p = GSON.fromJson(e.getValue(), int[].class);
			for (int i = 0; i < p.length; i += 3) {
				dibujo.put(new BlockPos(p[i], p[i + 1], p[i + 2]), b);
			}
		}
		if (!Files.exists(archivo)) {
			return;
		}
		try (Reader r = Files.newBufferedReader(archivo)) {
			Huella h = GSON.fromJson(r, Huella.class);
			Map<BlockPos, BlockState> habia = new HashMap<>();
			h.antes.forEach((p, b) -> {
				String[] n = p.split(" ");
				habia.put(new BlockPos(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2])), estado(b));
			});
			antes = habia;
			retirar(s.overworld(), new BlockPos(h.x, h.y, h.z), false, true);
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede leer dónde quedó el globo de carga", e);
		}
	}

	private static BlockState estado(String cual) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, cual, false).blockState();
		} catch (CommandSyntaxException e) {
			throw new IllegalArgumentException(cual, e);
		}
	}

	/** Lo que ocupa el globo y un poco más: ahí no se rompe ni se coloca nada. */
	public static boolean protege(Level nivel, BlockPos p) {
		if (sitio == null || nivel.dimension() != Level.OVERWORLD) {
			return false;
		}
		int lado = Math.max(Math.abs(p.getX() - sitio.getX()), Math.abs(p.getZ() - sitio.getZ())), y = p.getY() - sitio.getY();
		return y >= -2 && y <= ALTO + 1 + Math.max(0, sube) && lado <= (y < BOCA ? CESTA + 2 : TELA + 1);
	}

	/** Dónde está el cofre, o null si no hay globo. */
	static Vec3 donde() {
		return sitio == null ? null : Vec3.atCenterOf(sitio.above());
	}

	/** Si todavía se puede ir a por la carga: ni la han abierto ni se está yendo. */
	static boolean queda() {
		return sitio != null && !abierto && !ocupado && sube < 0;
	}

	/** Cómo ha acabado: solo a quienes iban a por él. */
	private static void decir(UUID menos, String texto) {
		Notificaciones.aTodos(Notificaciones.Tipo.EVENTOS, Texto.destacado("evento", texto), j -> !j.getUUID().equals(menos) && (VAN.contains(j.getUUID()) || PELEAN.containsKey(j.getUUID())));
	}

	// --- Cuándo -------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer s) {
		if (sube >= 0) {
			if (s.getTickCount() % PASO == 0) {
				subir(s.overworld());
			}
			return;
		}
		if (s.getTickCount() % SEGUNDO != 0 || ocupado) {
			return;
		}
		if (sitio == null) {
			long hay = s.getPlayerList().getPlayers().stream().filter(Sesion::iniciada).count();
			if (hay == 0) {
				falta = Math.max(falta, MARGEN);
			} else if ((falta -= SEGUNDO) <= 0 && toca(hay) && !Juegos.ocupados() && !Caza.enMarcha()) {
				ocupado = true;
				buscar(s.overworld(), INTENTOS);
			}
			return;
		}
		if ((falta -= SEGUNDO) <= 0) {
			falta = MARGEN;
			if (!abierto) {
				decir(null, "&fEl &lglobo de carga &fse ha ido sin que nadie abriera el cofre.");
			}
			retirar(s.overworld(), sitio, abierto, false);
		} else if (!abierto && falta % (30 * SEGUNDO) == 0) {
			bengala(s.overworld());
		}
	}

	/** Los minutos de un aterrizaje al siguiente: cuantos menos hay para ir a por él, más tarda. */
	private static int cada(long hay) {
		return hay >= 8 ? 60 : hay >= 3 ? 90 : 120;
	}

	/** Cuenta desde el último aterrizaje, que se guarda: ni reiniciar ni volver a entrar lo adelantan. */
	private static boolean toca(long hay) {
		Marcador.Estado e = Parcelas.juegos();
		long ya = System.currentTimeMillis();
		if (e.globo == 0 || e.globo > ya) {
			e.globo = ya;
			Parcelas.guardar();
		}
		return ya - e.globo >= cada(hay) * (PRUEBA == null ? 60_000L : 1000L);
	}

	/** Se ve desde lejos y no hace daño. */
	private static void bengala(ServerLevel nivel) {
		if (!nivel.hasNearbyAlivePlayer(sitio.getX(), sitio.getY(), sitio.getZ(), 160)) {
			return;
		}
		ItemStack cohete = new ItemStack(Items.FIREWORK_ROCKET);
		cohete.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(FireworkExplosion.Shape.LARGE_BALL, IntList.of(0xFFD23F, 0xFFFFFF), IntList.of(0x2B5C9E), true, false))));
		nivel.addFreshEntity(new FireworkRocketEntity(nivel, sitio.getX() + 0.5, sitio.getY() + ALTO + 1, sitio.getZ() + 0.5, cohete));
	}

	// --- Dónde --------------------------------------------------------------------------------------------

	/** Prueba sitios de uno en uno. Se generan en segundo plano: cargarlos aquí mismo congelaría el servidor. */
	private static void buscar(ServerLevel nivel, int quedan) {
		if (quedan == 0) {
			CalvosCraft.LOG.info("El globo de carga no ha encontrado sitio");
			falta = OTRO_INTENTO;
			ocupado = false;
			return;
		}
		ChunkPos chunk = azar(nivel);
		Trozos.cargar(nivel, chunk, 1, vale -> {
			BlockPos p = vale ? hueco(nivel, chunk) : null;
			if (p == null || !colocar(nivel, p)) {
				buscar(nivel, quedan - 1);
			}
		});
	}

	private static ChunkPos azar(ServerLevel nivel) {
		while (true) {
			double angulo = nivel.getRandom().nextDouble() * Math.PI * 2, lejos = CERCA + nivel.getRandom().nextDouble() * 1.5 * (LEJOS - CERCA);
			int x = (int) (Math.sin(angulo) * lejos), z = (int) (-Math.cos(angulo) * lejos);
			int radio = Plano.radio(x, z);
			if (radio >= CERCA && radio <= LEJOS && nivel.getWorldBorder().isWithinBounds(x, z)) {
				return ChunkPos.containing(new BlockPos(x, 0, z));
			}
		}
	}

	/** Un llano seco y despejado donde nadie ha construido, o null. */
	private static BlockPos hueco(ServerLevel nivel, ChunkPos c) {
		if (Bases.cerca(c)) {
			return null;
		}
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				var chunk = nivel.getChunk(c.x() + x, c.z() + z);
				if (chunk.getInhabitedTime() > HABITADO || chunk.getBlockEntitiesPos().stream().anyMatch(p -> p.getY() > nivel.getSeaLevel() - 8)) {
					return null;
				}
			}
		}
		for (int i = 0; i < 64; i++) {
			int x = c.getMinBlockX() + (i % 8) * 2, z = c.getMinBlockZ() + (i / 8) * 2;
			BlockPos p = new BlockPos(x, nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
			if (p.getY() >= nivel.getSeaLevel() && !Caza.cerca(p) && llano(nivel, p) && alrededor(nivel, p).size() >= RONDA * 3 / 4 && dibujo.keySet().stream().allMatch(d -> libre(nivel, p.offset(d)))) {
				return p;
			}
		}
		return null;
	}

	/** Suelo firme bajo la cesta, con un escalón como mucho, y ninguna copa de árbol donde va la tela. */
	private static boolean llano(ServerLevel nivel, BlockPos p) {
		for (int x = -TELA; x <= TELA; x++) {
			for (int z = -TELA; z <= TELA; z++) {
				int lado = Math.max(Math.abs(x), Math.abs(z)), alto = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX() + x, p.getZ() + z) - p.getY();
				if (alto > (lado < CESTA ? 0 : lado == CESTA ? 1 : BOCA)) {
					return false;
				}
				if (lado < CESTA) {
					BlockPos suelo = p.offset(x, alto - 1, z);
					BlockState b = nivel.getBlockState(suelo);
					if (alto < -1 || !b.getFluidState().isEmpty() || b.is(BlockTags.LEAVES) || !b.isFaceSturdy(nivel, suelo, Direction.UP)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static boolean libre(ServerLevel nivel, BlockPos b) {
		BlockState hay = nivel.getBlockState(b);
		return hay.isAir() || hay.canBeReplaced() && hay.getFluidState().isEmpty();
	}

	// --- Llega y se va ------------------------------------------------------------------------------------

	private static boolean colocar(ServerLevel nivel, BlockPos p) {
		Map<BlockPos, BlockState> habia = new HashMap<>();
		for (BlockPos d : dibujo.keySet()) {
			BlockPos b = p.offset(d);
			BlockState hay = nivel.getBlockState(b);
			if (hay.isAir()) {
				continue;
			}
			habia.put(b, hay);
			if (hay.getBlock() instanceof DoublePlantBlock) { // La otra mitad se quedaría flotando.
				BlockPos otra = hay.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? b.above() : b.below();
				habia.put(otra, nivel.getBlockState(otra));
			}
		}
		Map<String, String> texto = new HashMap<>();
		habia.forEach((b, e) -> texto.put(b.getX() + " " + b.getY() + " " + b.getZ(), BlockStateParser.serialize(e)));
		try {
			Archivos.escribir(archivo, GSON.toJson(new Huella(p.getX(), p.getY(), p.getZ(), texto)));
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se puede apuntar dónde aterriza el globo de carga: no sale", e);
			falta = 60 * MINUTO;
			ocupado = false;
			return true;
		}
		List<BlockPos> puestos = alrededor(nivel, p); // Antes de colocarlo: después, lo más alto es la tela.
		habia.keySet().forEach(b -> nivel.setBlock(b, Blocks.AIR.defaultBlockState(), PONER));
		dibujo.forEach((d, b) -> nivel.setBlock(p.offset(d), b, PONER));
		if (nivel.getBlockEntity(p.above()) instanceof ChestBlockEntity cofre) {
			cofre.setLootTable(BOTIN);
			cofre.setLootTableSeed(nivel.getRandom().nextLong());
		}
		sitio = p.immutable();
		antes = habia;
		abierto = ocupado = false;
		PELEAN.clear();
		VAN.clear();
		falta = ESTANCIA;
		Parcelas.juegos().globo = System.currentTimeMillis();
		Parcelas.guardar();
		Juegos.aplazar();
		for (int i = 0; i < GUARDIAS; i++) {
			guardia(nivel, i == 0 ? EntityTypes.VINDICATOR : EntityTypes.PILLAGER, puestos.get(i * puestos.size() / GUARDIAS));
		}
		CalvosCraft.LOG.info("Globo de carga en {} {} {}", p.getX(), p.getY(), p.getZ());
		nivel.getServer().getPlayerList().getPlayers().stream().filter(j -> Sesion.iniciada(j) && !Juegos.juega(j)).forEach(Carga::avisar);
		return true;
	}

	/** Dónde se puede estar de pie alrededor de la cesta, casi a su altura y en orden: desde ahí se llega andando. */
	private static List<BlockPos> alrededor(ServerLevel nivel, BlockPos p) {
		List<BlockPos> sitios = new ArrayList<>();
		for (int i = 0; i < RONDA; i++) {
			double a = Math.PI * 2 * i / RONDA;
			BlockPos b = nivel.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p.offset((int) Math.round(Math.sin(a) * 5.5), 0, (int) Math.round(Math.cos(a) * 5.5)));
			if (Math.abs(b.getY() - p.getY()) <= 3 && nivel.getFluidState(b.below()).isEmpty()) {
				sitios.add(b);
			}
		}
		return sitios;
	}

	private static void guardia(ServerLevel nivel, EntityType<? extends Raider> cual, BlockPos p) {
		Raider g = cual.create(nivel, EntitySpawnReason.EVENT);
		g.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, (float) Math.toDegrees(Math.atan2(sitio.getX() - p.getX(), p.getZ() - sitio.getZ())), 0);
		g.finalizeSpawn(nivel, nivel.getCurrentDifficultyAt(p), EntitySpawnReason.EVENT, null);
		g.setCanJoinRaid(false);
		g.setPersistenceRequired();
		g.setHomeTo(sitio, 14);
		g.addTag(ETIQUETA);
		nivel.addFreshEntity(g);
	}

	private static void avisar(ServerPlayer j) {
		var linea = Texto.destacado("evento", "&f&lUn globo de carga &fha aterrizado al &e" + rumbo() + " &fde la ciudad. Vence a los guardias y abre el cofre para conseguir la carga. " + (primero(j.getUUID()) ? "&e¤" + PREMIO + " &fpara cada uno que ayude a vencerlos. " : Marcador.cabe(j.getUUID(), MONEDAS) < MONEDAS ? "" : "&e¤" + MONEDAS + " &fpara cada participante. "));
		j.sendSystemMessage(linea.append(Texto.boton("&a[Ver el camino]", "/globo", "&fTe indica por dónde ir")));
		if (Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS)) {
			Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.2F);
		}
	}

	private static String rumbo() {
		return RUMBOS[Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(sitio.getX(), -sitio.getZ())) / 45), 8)];
	}

	/** Se va. @param suelta si lo que quede en el cofre cae al suelo; @param viejo si es el de una sesión anterior, que pudo cortarse mientras subía */
	private static void retirar(ServerLevel nivel, BlockPos p, boolean suelta, boolean viejo) {
		ocupado = true;
		Trozos.cargar(nivel, ChunkPos.containing(p), 1, vale -> {
			if (!vale) {
				CalvosCraft.LOG.warn("No se ha podido retirar el globo de carga; se hará al arrancar");
				sitio = null;
				ocupado = false;
				return;
			}
			if (nivel.getBlockEntity(p.above()) instanceof ChestBlockEntity cofre) {
				if (suelta) {
					Containers.dropContents(nivel, p.above(), cofre);
				}
				cofre.setLootTable(null);
				cofre.clearContent();
			}
			nivel.getEntitiesOfClass(Raider.class, new AABB(p).inflate(64), g -> g.entityTags().contains(ETIQUETA)).forEach(Entity::discard);
			if (!viejo && nivel.hasNearbyAlivePlayer(p.getX(), p.getY(), p.getZ(), 128)) {
				nivel.playSound(null, p.above(6), SoundEvents.FIRECHARGE_USE, SoundSource.AMBIENT, 3, 0.5F);
				sube = 0;
				return;
			}
			for (int y = 0; y <= (viejo ? SUBIDA : 0); y++) {
				quitar(nivel, p.above(y));
			}
			terminar(nivel, p);
		});
	}

	/** Un bloque más arriba: solo se toca lo que cambia. Si encuentra algo por encima, se acaba ahí. */
	private static void subir(ServerLevel nivel) {
		BlockPos ahora = sitio.above(sube), arriba = ahora.above();
		boolean cabe = sube < SUBIDA && dibujo.keySet().stream().allMatch(d -> dibujo.containsKey(d.above()) || nivel.getBlockState(arriba.offset(d)).isAir());
		if (!cabe) {
			quitar(nivel, ahora);
			nivel.sendParticles(ParticleTypes.CLOUD, ahora.getX() + 0.5, ahora.getY() + 16, ahora.getZ() + 0.5, 250, 3.5, 6, 3.5, 0.05);
			terminar(nivel, sitio);
			return;
		}
		dibujo.forEach((d, b) -> {
			BlockPos p = arriba.offset(d);
			if (nivel.getBlockState(p) != b) {
				nivel.setBlock(p, b, PONER);
			}
			if (!dibujo.containsKey(d.below())) {
				nivel.setBlock(ahora.offset(d), Blocks.AIR.defaultBlockState(), PONER);
			}
		});
		sube++;
	}

	private static void quitar(ServerLevel nivel, BlockPos p) {
		dibujo.forEach((d, b) -> {
			BlockPos donde = p.offset(d);
			if (nivel.getBlockState(donde).is(b.getBlock())) {
				nivel.setBlock(donde, Blocks.AIR.defaultBlockState(), PONER);
			}
		});
	}

	/** Repone lo que había y olvida el sitio. */
	private static void terminar(ServerLevel nivel, BlockPos p) {
		antes.forEach((donde, b) -> {
			if (nivel.getBlockState(donde).isAir()) {
				nivel.setBlock(donde, b, PONER);
			}
		});
		sitio = null;
		sube = -1;
		ocupado = false;
		CalvosCraft.LOG.info("El globo de carga de {} {} {} se ha ido", p.getX(), p.getY(), p.getZ());
		try {
			Files.deleteIfExists(archivo);
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido borrar {}", archivo, e);
		}
	}

	// --- Lo que hacen los jugadores -------------------------------------------------------------------------

	/** Alguien toca el cofre. @return si se le abre */
	private static boolean tocar(ServerPlayer j, InteractionHand mano) {
		List<Raider> guardias = j.level().getEntitiesOfClass(Raider.class, new AABB(sitio).inflate(48), g -> g.isAlive() && g.entityTags().contains(ETIQUETA));
		if (!guardias.isEmpty()) {
			if (mano == InteractionHand.MAIN_HAND) {
				guardias.forEach(g -> g.addEffect(new MobEffectInstance(MobEffects.GLOWING, 10 * SEGUNDO, 0, false, false)));
				j.sendSystemMessage(Texto.de("&fVence a los guardias para abrir el cofre. " + (guardias.size() == 1 ? "Queda &e1" : "Quedan &e" + guardias.size())), true);
			}
			return false;
		}
		if (!abierto) {
			abierto = true;
			falta = RECOGIDA;
			int cobra = cobrar(j.getUUID());
			j.level().getEntitiesOfClass(ServerPlayer.class, new AABB(sitio).inflate(48), x -> !x.isSpectator()).forEach(x -> {
				Semana.sumar(x, "globo", 1);
				int suyo = x != j && PELEAN.containsKey(x.getUUID()) ? cobrar(x.getUUID()) : 0;
				if (suyo > 0) {
					x.sendSystemMessage(Texto.aviso("&aHas ayudado a conseguir la carga del globo. &e+¤" + suyo));
				}
			});
			j.sendSystemMessage(Texto.aviso("&a&l¡La carga es tuya! " + (cobra > 0 ? "&fRecibes también &e¤" + cobra + "&f. " : "&f") + "El globo despega en 2 minutos."));
			Juegos.sonar(j, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.2F);
			decir(j.getUUID(), "&e" + Parcelas.nombre(j.getUUID()) + " &fha conseguido la carga del globo.");
			CalvosCraft.LOG.info("{} abre el globo de carga y se lleva {} monedas", j.getGameProfile().name(), cobra);
		}
		return true;
	}

	/** Si hoy no ha cobrado aún el premio. */
	private static boolean primero(UUID id) {
		return Parcelas.cuenta(id).diaGlobo != Economia.hoy();
	}

	/** Su parte, si ha ayudado a conseguir la carga o ha abierto el cofre. @return lo que cobra */
	private static int cobrar(UUID id) {
		if (!primero(id) || PELEAN.getOrDefault(id, 0F) < AYUDA) {
			return Marcador.sumar(id, MONEDAS, MOTIVO);
		}
		Parcelas.cambiar(id, c -> c.diaGlobo = Economia.hoy());
		Parcelas.repartir(Map.of(id, PREMIO), MOTIVO);
		return PREMIO;
	}

	/** {@code /globo} */
	static void guiar(ServerPlayer j) {
		if (sitio == null) {
			j.sendSystemMessage(Texto.aviso("&cAhora no hay ningún globo de carga. Te avisaremos en el chat cuando aterrice uno."));
			return;
		}
		if (!queda()) {
			j.sendSystemMessage(Texto.aviso(abierto ? "&cOtro jugador ha conseguido la carga de este globo. &fTe avisaremos en el chat cuando aterrice otro." : "&cEl globo de carga está a punto de despegar. &fTe avisaremos en el chat cuando aterrice otro."));
			return;
		}
		VAN.add(j.getUUID());
		Seguimiento.buscar(j, Seguimiento.GLOBO);
		j.sendSystemMessage(Texto.aviso("&fSigue la flecha. Vence a los guardias y abre el cofre."));
	}
}
