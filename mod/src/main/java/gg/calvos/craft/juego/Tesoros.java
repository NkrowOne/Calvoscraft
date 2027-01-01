package gg.calvos.craft.juego;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AvisoPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Los mapas del tesoro: los llevan algunos {@link Cabecillas}, uno al día como mucho para cada jugador. La flecha de {@link Seguimiento} lleva hasta un cofre
 * con guardianes, que solo puede abrir su dueño. El cofre se coloca cuando se acerca y se retira cuando se aleja: en el mundo no queda nada.
 */
public final class Tesoros {
	/** Lo que paga el más sencillo, además de los objetos, y lo que suma cada guardián de más. */
	static final int PAGA = 300, POR_GUARDIAN = 75;
	/** Cuántos lo guardan, según lo peligroso que fuera el cabecilla que llevaba el mapa. */
	static final int POCOS = 3, MUCHOS = 5;
	private static final String[] CUANTOS = {"tres", "cuatro", "cinco"};
	private static final int SEGUNDO = 20;
	private static final long DURA = 25 * 60 * 1000;
	/** A cuántos bloques del cabecilla está, y cuántos sitios se miran hasta dar con uno. */
	private static final int CERCA = 220, LEJOS = 420, INTENTOS = 12;
	/** A qué distancia se coloca el cofre, aparecen los guardianes y se retira todo. */
	private static final int COFRE = 56, GUARDIA = 26, ADIOS = 80;
	private static final int ABIERTO = 6 * SEGUNDO;
	private static final int PONER = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	private static final ResourceKey<LootTable> BOTIN = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "tesoro"));

	/** El cofre que está puesto en el mundo para un jugador. */
	private static final class Puesto {
		final BlockPos sitio;
		final BlockState antes;
		final List<Mob> guardianes = new ArrayList<>();
		boolean salieron;
		/** Cuándo se retira, si ya se ha abierto. */
		int cierra;

		Puesto(BlockPos sitio, BlockState antes) {
			this.sitio = sitio;
			this.antes = antes;
		}

		long quedan() {
			// Los que se han quedado en una zona sin cargar siguen ahí.
			return this.guardianes.stream().filter(g -> !g.isDeadOrDying() && (!g.isRemoved() || g.getRemovalReason().shouldSave())).count();
		}
	}

	private static final Map<UUID, Puesto> PUESTOS = new HashMap<>();
	/** Los que ya han vencido a los guardianes y se han alejado antes de abrirlo. */
	private static final Map<UUID, BlockPos> VENCIDOS = new HashMap<>();

	private Tesoros() {
	}

	public static void registrar() {
		PlayerBlockBreakEvents.BEFORE.register((nivel, j, p, b, be) -> dueno(nivel, p) == null);
		UseBlockCallback.EVENT.register((j, nivel, mano, golpe) -> {
			UUID de = nivel.isClientSide() ? null : dueno(nivel, golpe.getBlockPos());
			if (de == null || !(j instanceof ServerPlayer sp)) {
				return InteractionResult.PASS;
			}
			if (mano == InteractionHand.MAIN_HAND) {
				tocar(sp, de);
			}
			sp.containerMenu.sendAllDataToRemote();
			return InteractionResult.FAIL;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((red, s) -> s.execute(() -> retirar(s.overworld(), red.player.getUUID())));
	}

	/** De quién es el cofre que hay ahí, o null si no es de un tesoro. */
	private static UUID dueno(Level nivel, BlockPos p) {
		if (PUESTOS.isEmpty() || nivel.dimension() != Level.OVERWORLD) {
			return null;
		}
		return PUESTOS.entrySet().stream().filter(e -> e.getValue().sitio.equals(p)).map(Map.Entry::getKey).findFirst().orElse(null);
	}

	/** Dónde está el suyo, o null si no tiene ninguno. */
	private static BlockPos donde(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.tesoro == null || c.tesoroHasta < System.currentTimeMillis() ? null : new BlockPos(c.tesoro.x(), c.tesoro.y(), c.tesoro.z());
	}

	static boolean tiene(ServerPlayer j) {
		return donde(j.getUUID()) != null;
	}

	/** Los guardianes del suyo. Los mapas de antes de que variaran no lo dicen. */
	private static int guardianes(UUID id) {
		return Math.clamp(Parcelas.cuenta(id).tesoroGuardianes, POCOS, MUCHOS);
	}

	/** Lo que paga un cofre con esos guardianes. */
	static int paga(int guardianes) {
		return PAGA + POR_GUARDIAN * (guardianes - POCOS);
	}

	/** Si hoy todavía le puede salir un mapa. */
	static boolean puede(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).diaTesoro != Economia.hoy() && !tiene(j);
	}

	/** Para la línea de arriba. @param lleno el tiempo que queda, de 0 a 1 */
	record Rastro(Vec3 sitio, int minutos, float lleno) {
	}

	static Rastro rastro(ServerPlayer j) {
		BlockPos p = donde(j.getUUID());
		if (p == null) {
			return null;
		}
		long queda = Parcelas.cuenta(j.getUUID()).tesoroHasta - System.currentTimeMillis();
		return new Rastro(Vec3.atBottomCenterOf(p), (int) (queda / 60_000) + 1, Math.clamp(queda / (float) DURA, 0, 1));
	}

	// --- Dónde está -------------------------------------------------------------------------------------------

	/** El cabecilla llevaba un mapa: se busca un sitio y, cuando lo hay, se le da. */
	static void dar(ServerPlayer j, String quien, int guardianes) {
		if (puede(j)) {
			buscar(j, j.position(), quien, guardianes, INTENTOS);
		}
	}

	private static void buscar(ServerPlayer j, Vec3 desde, String quien, int guardianes, int intentos) {
		if (intentos == 0 || j.hasDisconnected()) {
			CalvosCraft.LOG.info("Mapa del tesoro: no hay sitio para {}", j.getGameProfile().name());
			return;
		}
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		double a = j.getRandom().nextDouble() * Math.PI * 2, lejos = CERCA + j.getRandom().nextDouble() * (LEJOS - CERCA);
		BlockPos p = BlockPos.containing(desde.x + Math.sin(a) * lejos, 0, desde.z + Math.cos(a) * lejos);
		if (Proteccion.ciudad(nivel, p.getX(), p.getZ()) || nivel.getWorldBorder().getDistanceToBorder(p.getX(), p.getZ()) < 48) {
			buscar(j, desde, quien, guardianes, intentos - 1);
			return;
		}
		ChunkPos c = ChunkPos.containing(p);
		Trozos.cargar(nivel, c, 1, vale -> {
			BlockPos sitio = vale ? claro(nivel, c) : null;
			if (sitio == null) {
				buscar(j, desde, quien, guardianes, intentos - 1);
			} else if (!j.hasDisconnected() && !tiene(j)) {
				entregar(j, sitio, quien, guardianes);
			}
		});
	}

	/** Un sitio llano a la vista, donde no viva nadie. */
	private static BlockPos claro(ServerLevel nivel, ChunkPos c) {
		var chunk = nivel.getChunk(c.x(), c.z());
		if (Bases.cerca(c) || chunk.getInhabitedTime() > Carga.HABITADO || !chunk.getBlockEntitiesPos().stream().allMatch(p -> p.getY() < nivel.getSeaLevel() - 8)) {
			return null;
		}
		for (int i = 0; i < 24; i++) {
			int x = c.getMinBlockX() + 2 + nivel.getRandom().nextInt(12), z = c.getMinBlockZ() + 2 + nivel.getRandom().nextInt(12);
			BlockPos p = new BlockPos(x, nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (p.getY() >= nivel.getSeaLevel() && !Proteccion.ciudad(nivel, x, z) && libre(nivel.getBlockState(p)) && Cabecillas.vale(nivel, p, 3) && llano(nivel, p)) {
				return p;
			}
		}
		return null;
	}

	/** Lo que el cofre puede ocupar y reponer después: aire, hierba o una capa de nieve. */
	private static boolean libre(BlockState b) {
		return b.isAir() || b.canBeReplaced() && b.getFluidState().isEmpty() && !b.hasBlockEntity();
	}

	private static boolean llano(ServerLevel nivel, BlockPos p) {
		for (int x = -2; x <= 2; x += 2) {
			for (int z = -2; z <= 2; z += 2) {
				if (Math.abs(nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX() + x, p.getZ() + z) - p.getY()) > 1) {
					return false;
				}
			}
		}
		return true;
	}

	private static void entregar(ServerPlayer j, BlockPos p, String quien, int guardianes) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.diaTesoro = Economia.hoy();
			c.tesoro = new Parcelas.Sitio(p.getX(), p.getY(), p.getZ());
			c.tesoroHasta = System.currentTimeMillis() + DURA;
			c.tesoroGuardianes = guardianes;
		});
		VENCIDOS.remove(j.getUUID());
		Seguimiento.buscar(j, Seguimiento.TESORO);
		Misiones.sonar(j, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1, 0.9F);
		String dice = "Sigue la flecha, vence a los " + CUANTOS[guardianes - POCOS] + " guardianes y gana ¤" + paga(guardianes) + ".";
		if (!Peticiones.avisar(j, new AvisoPayload("tesoro", "salvaje", quien == null ? "Mapa" : "Mapa de " + quien, "Tesoro", DURA / 60_000 + " min", dice, 7 * SEGUNDO))) {
			LogroDeSerie.mostrar(j, new ItemStack(Items.FILLED_MAP), "Mapa del tesoro");
			j.sendSystemMessage(Texto.aviso("&e&lMapa del tesoro. &f" + dice + " Tienes " + DURA / 60_000 + " minutos. Si dejas de verla, escribe &e/tesoro&f."));
		}
		CalvosCraft.LOG.info("Mapa del tesoro para {}: {}, con {} guardianes", j.getGameProfile().name(), p.toShortString(), guardianes);
	}

	// --- El cofre ---------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % SEGUNDO != 0) {
			return;
		}
		ServerLevel nivel = s.overworld();
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
			Puesto abierto = PUESTOS.get(j.getUUID());
			if (abierto != null && abierto.cierra > 0) {
				if (s.getTickCount() >= abierto.cierra) {
					retirar(nivel, j.getUUID());
				}
			} else if (c.tesoro != null && Sesion.iniciada(j)) {
				vigilar(nivel, j, c);
			}
		}
	}

	private static void vigilar(ServerLevel nivel, ServerPlayer j, Parcelas.Cuenta c) {
		BlockPos p = new BlockPos(c.tesoro.x(), c.tesoro.y(), c.tesoro.z());
		Puesto x = PUESTOS.get(j.getUUID());
		boolean aqui = j.level() == nivel && j.isAlive() && !j.isSpectator();
		double lejos = aqui ? Math.hypot(j.getX() - p.getX(), j.getZ() - p.getZ()) : Double.MAX_VALUE;
		if (c.tesoroHasta < System.currentTimeMillis() && (x == null || !x.salieron || lejos > GUARDIA)) { // A quien ya está luchando se le deja terminar.
			retirar(nivel, j.getUUID());
			Parcelas.cambiar(j.getUUID(), y -> y.tesoro = null);
			if (c.diaTesoro == Economia.hoy()) {
				j.sendSystemMessage(Texto.aviso("&cHa pasado el tiempo y el tesoro ya no está. &fOtro cabecilla puede llevar un mapa mañana."));
			}
			return;
		}
		if (lejos > ADIOS) {
			retirar(nivel, j.getUUID());
			return;
		}
		if (lejos > COFRE && x == null) {
			return;
		}
		if (x == null) {
			x = new Puesto(p, nivel.getBlockState(p).is(Blocks.CHEST) ? Blocks.AIR.defaultBlockState() : nivel.getBlockState(p));
			x.salieron = p.equals(VENCIDOS.get(j.getUUID()));
			PUESTOS.put(j.getUUID(), x);
		}
		if (!nivel.getBlockState(p).is(Blocks.CHEST)) {
			nivel.setBlock(p, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.getNearest((int) (j.getX() - p.getX()), 0, (int) (j.getZ() - p.getZ()), Direction.NORTH)), PONER);
		}
		if (!x.salieron && lejos < GUARDIA && Math.abs(j.getY() - p.getY()) < GUARDIA) {
			salir(nivel, j, x);
		}
		nivel.sendParticles(j, ParticleTypes.WAX_ON, true, false, p.getX() + 0.5, p.getY() + 1.1, p.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0);
	}

	private static void salir(ServerLevel nivel, ServerPlayer j, Puesto x) {
		x.salieron = true;
		int cuantos = guardianes(j.getUUID());
		for (int i = 0; i < 40 && x.guardianes.size() < cuantos; i++) {
			double a = nivel.getRandom().nextDouble() * Math.PI * 2;
			BlockPos p = nivel.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x.sitio.offset((int) Math.round(Math.sin(a) * 3.5), 0, (int) Math.round(Math.cos(a) * 3.5)));
			if (Math.abs(p.getY() - x.sitio.getY()) <= 3 && Cabecillas.vale(nivel, p, 2)) {
				Mob g = Cabecillas.crear(nivel, Cabecillas.guardian(nivel, p, x.guardianes.size()), p);
				g.setHomeTo(x.sitio, 14);
				g.setTarget(j);
				Cabecillas.soltar(nivel, g);
				nivel.sendParticles(ParticleTypes.POOF, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 12, 0.3, 0.6, 0.3, 0.02);
				x.guardianes.add(g);
			}
		}
		if (!x.guardianes.isEmpty()) {
			Misiones.sonar(j, SoundEvents.PILLAGER_CELEBRATE, 0.8F, 0.7F);
			j.sendSystemMessage(Texto.de("&c&lEl tesoro tiene guardianes"), true);
		}
	}

	private static void tocar(ServerPlayer j, UUID de) {
		Puesto x = PUESTOS.get(de);
		if (x.cierra > 0) {
			return;
		}
		if (!j.getUUID().equals(de)) {
			j.sendSystemMessage(Texto.de("&fEste tesoro es de &e" + Parcelas.nombre(de)), true);
			return;
		}
		long quedan = x.quedan();
		if (quedan > 0) {
			x.guardianes.forEach(g -> g.addEffect(new MobEffectInstance(MobEffects.GLOWING, 10 * SEGUNDO, 0, false, false)));
			j.sendSystemMessage(Texto.de("&fVence a los guardianes para abrir el cofre. " + (quedan == 1 ? "Queda &e1" : "Quedan &e" + quedan)), true);
			return;
		}
		abrir(j, x);
	}

	private static void abrir(ServerPlayer j, Puesto x) {
		ServerLevel nivel = j.level();
		x.cierra = nivel.getServer().getTickCount() + ABIERTO;
		Parcelas.cambiar(j.getUUID(), c -> c.tesoro = null);
		VENCIDOS.remove(j.getUUID());
		int cobra = paga(guardianes(j.getUUID()));
		Parcelas.repartir(Map.of(j.getUUID(), cobra), "Tesoros");
		Vec3 centro = Vec3.atCenterOf(x.sitio);
		nivel.getServer().reloadableRegistries().getLootTable(BOTIN)
			.getRandomItems(new LootParams.Builder(nivel).withParameter(LootContextParams.ORIGIN, centro).create(LootContextParamSets.CHEST))
			.forEach((ItemStack premio) -> Baul.entregar(j, premio));
		nivel.blockEvent(x.sitio, Blocks.CHEST, 1, 1);
		nivel.playSound(null, x.sitio, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.7F, 0.9F);
		nivel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, centro.x, centro.y + 0.5, centro.z, 40, 0.2, 0.3, 0.2, 0.25);
		Misiones.sonar(j, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.45F, 1.2F);
		String dice = "Recibes también los objetos del cofre.";
		if (!Peticiones.avisar(j, new AvisoPayload("tesoro", "monedas", "Lo has encontrado", "Tesoro", "+¤" + cobra, dice, 5 * SEGUNDO))) {
			LogroDeSerie.mostrar(j, new ItemStack(Items.CHEST), "Tesoro encontrado");
			j.sendSystemMessage(Texto.aviso("&aHas encontrado el tesoro: &e+¤" + cobra + "&f. " + dice));
		}
		CalvosCraft.LOG.info("{} abre su tesoro y cobra {}", j.getGameProfile().name(), cobra);
	}

	/** Quita el cofre y los guardianes, y repone lo que había. */
	private static void retirar(ServerLevel nivel, UUID id) {
		Puesto x = PUESTOS.remove(id);
		if (x == null) {
			return;
		}
		if (x.salieron && x.quedan() == 0) {
			VENCIDOS.put(id, x.sitio);
		}
		x.guardianes.forEach(Mob::discard);
		if (nivel.getBlockState(x.sitio).is(Blocks.CHEST)) {
			nivel.setBlock(x.sitio, x.antes, PONER);
			nivel.sendParticles(ParticleTypes.POOF, x.sitio.getX() + 0.5, x.sitio.getY() + 0.5, x.sitio.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.02);
		}
	}

	/** Al parar el servidor. */
	public static void retirar(MinecraftServer s) {
		List.copyOf(PUESTOS.keySet()).forEach(id -> retirar(s.overworld(), id));
	}

	// --- Lo que hacen los jugadores -------------------------------------------------------------------------------

	/** {@code /tesoro} */
	private static void guiar(ServerPlayer j) {
		if (!tiene(j)) {
			j.sendSystemMessage(Texto.aviso("&fNo tienes ningún mapa del tesoro. Los llevan algunos cabecillas, unas criaturas con nombre propio que rondan lejos de la ciudad."));
			return;
		}
		Seguimiento.buscar(j, Seguimiento.TESORO);
		j.sendSystemMessage(Texto.aviso(j.level().dimension() == Level.OVERWORLD
			? "&fSigue la flecha. Vence a los guardianes y abre el cofre para ganar &e¤" + paga(guardianes(j.getUUID())) + "&f." : "&fTu tesoro está en el mundo de la ciudad. Vuelve allí para seguir la flecha."));
	}

	static void comandos(CommandDispatcher<CommandSourceStack> d) {
		d.register(
			Commands.literal("tesoro")
				.executes(c -> Comandos.con(c, (j, x) -> guiar(j)))
				// Para probarlos sin esperar.
				.then(Commands.literal("dar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> Comandos.con(c, (j, x) -> buscar(j, j.position(), null, POCOS, INTENTOS)))
					.then(Commands.argument("guardianes", IntegerArgumentType.integer(POCOS, MUCHOS))
						.executes(c -> Comandos.con(c, (j, x) -> buscar(j, j.position(), null, IntegerArgumentType.getInteger(c, "guardianes"), INTENTOS)))))
				.then(Commands.literal("cabecilla").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> Comandos.con(c, (j, x) -> {
					if (!Cabecillas.aparecer(j)) {
						j.sendSystemMessage(Texto.aviso("&cAquí no hay sitio para un cabecilla."));
					}
				})))
		);
	}
}
