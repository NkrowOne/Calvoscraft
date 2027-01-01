package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Unit;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Los cabecillas: criaturas más grandes y fuertes que las demás, con nombre propio, que salen al paso de quien explora el mundo libre.
 * Quien ayuda a vencerlos cobra, y algunos llevan un mapa del tesoro ({@link Tesoros}). No se guardan con el mundo.
 */
public final class Cabecillas {
	static final String ETIQUETA = "cc_cabecilla";
	private static final int SEGUNDO = 20, MINUTO = 60 * SEGUNDO;
	/** Cada cuánto sale uno al paso de cada jugador, entre estos dos valores, y lo que tiene que haberse alejado del anterior. */
	private static final int PRONTO = 8 * MINUTO, TARDE = 15 * MINUTO, LEJOS = 150;
	private static final int REINTENTO = 5 * SEGUNDO, DURA = 5 * MINUTO;
	/** A cuántos bloques aparece, desde dónde se ve su barra y hasta dónde se le espera. */
	private static final int CERCA = 18, LARGO = 34, BARRA = 40, PERDIDO = 90;
	/** Cuánto daño hay que haberle hecho para cobrar. */
	private static final float PARTE = 0.25F;
	private static final double VIDA = 2.5, FUERZA = 1.4, TAMANO = 1.25;
	/** Uno de cada tantos lleva un mapa del tesoro, mientras no se tenga el del día. */
	private static final int MAPA = 2;
	static final String[] RUMBOS = {"norte", "nordeste", "este", "sudeste", "sur", "sudoeste", "oeste", "noroeste"};

	/** @param arma la que lleva en la mano, o null si le basta con lo suyo; @param casco si necesita cubrirse del sol */
	record Tipo(EntityType<? extends Mob> cual, String clase, int paga, Item arma, boolean casco, List<String> nombres) {
	}

	private static final Tipo ZOMBI = new Tipo(EntityTypes.ZOMBIE, "Zombi", 20, Items.IRON_SWORD, true, List.of("Mandíbula", "Tres Dedos", "Mal Aliento", "El Tieso"));
	private static final Tipo MOMIA = new Tipo(EntityTypes.HUSK, "Zombi del desierto", 20, Items.IRON_SWORD, false, List.of("Garganta Seca", "Polvorón", "Duna Vieja"));
	private static final Tipo ESQUELETO = new Tipo(EntityTypes.SKELETON, "Esqueleto", 25, null, true, List.of("Hueso Duro", "El Costillas", "Sin Pellejo"));
	private static final Tipo HELADO = new Tipo(EntityTypes.STRAY, "Esqueleto de la nieve", 25, null, true, List.of("Escarcha", "Dientes de Hielo", "El Tiritón"));
	private static final Tipo PANTANO = new Tipo(EntityTypes.BOGGED, "Esqueleto del pantano", 25, null, true, List.of("Musgo", "Barro Negro", "El Seta"));
	private static final Tipo ARANA = new Tipo(EntityTypes.SPIDER, "Araña", 20, null, false, List.of("Ocho Ojos", "La Tejedora", "Patas Largas"));
	private static final Tipo VINDICADOR = new Tipo(EntityTypes.VINDICATOR, "Saqueador", 35, Items.IRON_AXE, false, List.of("Ceja Partida", "El Leñador", "Hacha Mellada"));
	private static final Tipo BRUJA = new Tipo(EntityTypes.WITCH, "Bruja", 35, null, false, List.of("Matasanos", "Mala Mezcla", "Doña Verruga"));
	private static final Tipo WITHER = new Tipo(EntityTypes.WITHER_SKELETON, "Esqueleto del Wither", 40, Items.STONE_SWORD, false, List.of("Hollín", "Carbón Frío", "El Tiznado"));
	private static final Tipo BLAZE = new Tipo(EntityTypes.BLAZE, "Blaze", 40, null, false, List.of("Ascua", "Mechero", "Mala Llama"));

	/** Una de estas criaturas mientras está en el mundo. Quien guarda una mazmorra tiene, además, sus propios ataques (ver JefeMazmorra). */
	static class Vivo {
		final Mob mob;
		final Tipo tipo;
		final String nombre;
		final Map<UUID, Float> danos = new HashMap<>();
		final ServerBossEvent barra;
		final int hasta;
		/** La vida que le quedaba tras el último golpe. */
		float salud;

		Vivo(Mob mob, Tipo tipo, String nombre, int hasta) {
			this.mob = mob;
			this.tipo = tipo;
			this.nombre = nombre;
			this.hasta = hasta;
			this.salud = mob.getHealth();
			this.barra = new ServerBossEvent(UUID.randomUUID(), Texto.de("&f&l" + nombre + " &7· " + tipo.clase), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
		}

		/** Una vez por segundo. @param cerca quienes están alrededor, lejos incluso de su barra; @return si se queda */
		boolean sigue(ServerLevel nivel, List<ServerPlayer> cerca, int t) {
			return t <= this.hasta || this.mob.getHealth() < this.mob.getMaxHealth() && cerca.stream().anyMatch(j -> j.closerThan(this.mob, BARRA));
		}

		/** Ya vencida, con lo que ha ayudado cada uno en {@link #danos}. */
		void premiar(ServerLevel nivel) {
			boolean mapa = nivel.dimension() == Level.OVERWORLD && nivel.getRandom().nextInt(MAPA) == 0;
			this.danos.forEach((id, dano) -> {
				ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(id);
				if (j == null || dano < this.mob.getMaxHealth() * PARTE || j.isCreative()) {
					return;
				}
				int cobra = Explora.cobrar(id, this.tipo.paga, "Cabecillas");
				Misiones.sonar(j, SoundEvents.PLAYER_LEVELUP, 0.5F, 1.3F);
				j.sendSystemMessage(Texto.de("&aHas vencido a &l" + this.nombre + (cobra > 0 ? "&a: &e+¤" + cobra : "")), true);
				CalvosCraft.LOG.info("{} vence al cabecilla {} y cobra {}", j.getGameProfile().name(), this.nombre, cobra);
				if (mapa) {
					Tesoros.dar(j, this.nombre, this.tipo.paga >= 35 ? Tesoros.MUCHOS : this.tipo.paga >= 25 ? Tesoros.POCOS + 1 : Tesoros.POCOS);
				}
			});
		}
	}

	/** Lo que le queda a cada jugador para encontrarse con otro, y dónde fue el último. */
	private static final class Espera {
		int falta;
		Vec3 desde;
		Level donde;
	}

	private static final Map<Entity, Vivo> VIVOS = new IdentityHashMap<>();
	private static final Map<UUID, Espera> ESPERAN = new HashMap<>();
	/** Los que ha creado esta sesión: los demás que lleven la etiqueta son de otra y sobran. */
	private static final Set<Entity> PROPIOS = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final List<Entity> SOBRAN = new ArrayList<>();

	private Cabecillas() {
	}

	public static void registrar() {
		ServerEntityEvents.ENTITY_LOAD.register((e, nivel) -> {
			if (e.entityTags().contains(ETIQUETA) && !PROPIOS.contains(e)) {
				SOBRAN.add(e);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((e, nivel) -> PROPIOS.remove(e));
		// Quitar una mientras el juego recorre las del chunk detiene el servidor.
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			SOBRAN.forEach(Entity::discard);
			SOBRAN.clear();
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victima, fuente, base, dano, bloqueado) -> {
			Vivo v = VIVOS.get(victima);
			if (v != null) {
				if (fuente.getEntity() instanceof ServerPlayer j) {
					v.danos.merge(j.getUUID(), Math.max(0, v.salud - v.mob.getHealth()), Float::sum);
				}
				v.salud = v.mob.getHealth();
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			Vivo v = VIVOS.get(victima);
			if (v != null) {
				// El golpe que lo vence no pasa por AFTER_DAMAGE.
				if (fuente.getEntity() instanceof ServerPlayer j) {
					v.danos.merge(j.getUUID(), v.salud, Float::sum);
				}
				vencido(v);
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((red, s) -> s.execute(() -> {
			ESPERAN.remove(red.player.getUUID());
			Explora.olvidar(red.player.getUUID());
		}));
	}

	// --- Cuándo ------------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (t % SEGUNDO == 0) {
			List.copyOf(VIVOS.values()).forEach(v -> seguir(v, t));
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if ((t + j.getId()) % SEGUNDO == 0 && Explora.fuera(j) && j.level().dimension() != Level.END) {
				contar(j);
			}
		}
	}

	private static int otro(RandomSource azar) {
		return PRONTO + azar.nextInt(TARDE - PRONTO);
	}

	private static void contar(ServerPlayer j) {
		Espera e = ESPERAN.computeIfAbsent(j.getUUID(), k -> new Espera());
		if (e.donde == null) {
			e.falta = otro(j.getRandom());
			e.desde = j.position();
			e.donde = j.level();
		}
		e.falta -= SEGUNDO;
		if (e.falta > 0 || e.donde == j.level() && e.desde.closerThan(j.position(), LEJOS)) {
			return;
		}
		e.falta = REINTENTO;
		if (j.level().getDifficulty() != Difficulty.PEACEFUL && (Explora.resta(j.getUUID()) > 0 || j.level().dimension() == Level.OVERWORLD && Tesoros.puede(j)) && VIVOS.keySet().stream().noneMatch(x -> x.level() == j.level() && x.closerThan(j, PERDIDO))) {
			aparecer(j);
		}
	}

	// --- Dónde y cuál ------------------------------------------------------------------------------------------

	private static Tipo cual(ServerLevel nivel, BlockPos p, RandomSource azar) {
		if (nivel.dimension() == Level.NETHER) {
			return azar.nextInt(3) == 0 ? BLAZE : WITHER;
		}
		List<Tipo> hay = new ArrayList<>(List.of(ZOMBI, ESQUELETO, ARANA));
		if (nivel.canSeeSky(p)) {
			Holder<Biome> bioma = nivel.getBiome(p);
			if (bioma.is(BiomeTags.HAS_VILLAGE_DESERT) || bioma.is(BiomeTags.IS_BADLANDS)) {
				hay = new ArrayList<>(List.of(MOMIA, MOMIA, ARANA));
			} else if (bioma.value().coldEnoughToSnow(p, nivel.getSeaLevel())) {
				hay = new ArrayList<>(List.of(HELADO, HELADO, ZOMBI));
			} else if (bioma.is(BiomeTags.HAS_SWAMP_HUT)) {
				hay = new ArrayList<>(List.of(PANTANO, PANTANO, BRUJA));
			}
			hay.add(VINDICADOR);
		}
		hay.add(BRUJA);
		return hay.get(azar.nextInt(hay.size()));
	}

	/** El que guarda un tesoro: del paisaje en el que está. El primero y el cuarto llevan arco, y el quinto, un hacha. */
	static Tipo guardian(ServerLevel nivel, BlockPos p, int cual) {
		Holder<Biome> bioma = nivel.getBiome(p);
		boolean nieve = bioma.value().coldEnoughToSnow(p, nivel.getSeaLevel()), seco = bioma.is(BiomeTags.HAS_VILLAGE_DESERT) || bioma.is(BiomeTags.IS_BADLANDS);
		return cual == 4 ? VINDICADOR : cual % 3 == 0 ? nieve ? HELADO : ESQUELETO : seco ? MOMIA : ZOMBI;
	}

	/** Un sitio donde quepa, cerca del jugador y a su altura, en una zona en la que no viva nadie. */
	private static BlockPos sitio(ServerPlayer j, int alto) {
		ServerLevel nivel = j.level();
		RandomSource azar = j.getRandom();
		for (int i = 0; i < 24; i++) {
			double a = azar.nextDouble() * Math.PI * 2, lejos = CERCA + azar.nextDouble() * (LARGO - CERCA);
			int x = (int) (j.getX() + Math.sin(a) * lejos), z = (int) (j.getZ() + Math.cos(a) * lejos);
			LevelChunk chunk = nivel.getChunkSource().getChunkNow(x >> 4, z >> 4);
			if (chunk == null || chunk.getInhabitedTime() > Carga.HABITADO || !nivel.getWorldBorder().isWithinBounds(x, z) || Proteccion.ciudad(nivel, x, z) || Bases.cerca(chunk.getPos()) && nivel.dimension() == Level.OVERWORLD) {
				continue;
			}
			for (int y = j.getBlockY() + 7; y > j.getBlockY() - 8; y--) {
				BlockPos p = new BlockPos(x, y, z);
				if (vale(nivel, p, alto)) {
					return p;
				}
			}
		}
		return null;
	}

	/** Si se puede estar de pie ahí: suelo firme y aire en tres por tres. */
	static boolean vale(ServerLevel nivel, BlockPos p, int alto) {
		if (!nivel.getBlockState(p.below()).isFaceSturdy(nivel, p.below(), Direction.UP) || Carga.protege(nivel, p)) {
			return false;
		}
		for (BlockPos b : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, alto - 1, 1))) {
			boolean libre = b.getY() > p.getY() || b.getX() == p.getX() && b.getZ() == p.getZ();
			if (libre && !nivel.getBlockState(b).getCollisionShape(nivel, b).isEmpty() || !nivel.getFluidState(b).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	/** Uno cerca de ese jugador, si hay un sitio desde el que se pueda llegar hasta él. */
	static boolean aparecer(ServerPlayer j) {
		ServerLevel nivel = j.level();
		for (int i = 0; i < 3; i++) {
			BlockPos p = sitio(j, 3);
			if (p == null) {
				return false;
			}
			Tipo tipo = cual(nivel, p, j.getRandom());
			Mob m = crear(nivel, tipo, p);
			reforzar(m);
			m.setOnGround(true); // Sin pisar el suelo no busca caminos.
			Path camino = nivel.noCollision(m) ? m.getNavigation().createPath(j.blockPosition(), 2) : null;
			if (camino == null || !camino.canReach()) {
				m.discard();
				continue;
			}
			String nombre = tipo.nombres.get(j.getRandom().nextInt(tipo.nombres.size()));
			m.setCustomName(Texto.de("&c&l" + nombre));
			m.setCustomNameVisible(true);
			m.addEffect(new MobEffectInstance(MobEffects.GLOWING, DURA, 0, false, false));
			soltar(new Vivo(m, tipo, nombre, nivel.getServer().getTickCount() + DURA));
			for (ServerPlayer x : nivel.players()) {
				if (x.closerThan(m, PERDIDO) && Explora.fuera(x)) {
					// A quien va en grupo no le sale uno por cada jugador.
					Espera e = ESPERAN.computeIfAbsent(x.getUUID(), k -> new Espera());
					e.falta = otro(x.getRandom());
					e.desde = x.position();
					e.donde = nivel;
					Misiones.sonar(x, SoundEvents.PILLAGER_CELEBRATE, 0.8F, 0.7F);
					x.sendSystemMessage(Texto.de("&c&l" + nombre + " &fronda por aquí, al &e" + rumbo(x.position(), m.position())), true);
				}
			}
			CalvosCraft.LOG.info("Cabecilla {} ({}) en {} para {}", nombre, tipo.clase, p.toShortString(), j.getGameProfile().name());
			return true;
		}
		return false;
	}

	static String rumbo(Vec3 desde, Vec3 hasta) {
		return RUMBOS[Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(hasta.x - desde.x, desde.z - hasta.z)) / 45), 8)];
	}

	// --- La criatura -------------------------------------------------------------------------------------------

	/** Con lo que lleva puesto, sin añadirla aún al mundo. Lo que lleva no se le cae. */
	static Mob crear(ServerLevel nivel, Tipo tipo, BlockPos p) {
		Mob m = tipo.cual.create(nivel, EntitySpawnReason.EVENT);
		m.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, nivel.getRandom().nextFloat() * 360, 0);
		// Un zombi podría salir pequeño o montado en una gallina.
		SpawnGroupData datos = m instanceof Zombie ? new Zombie.ZombieGroupData(false, false) : null;
		if (tipo != ARANA) {
			m.finalizeSpawn(nivel, nivel.getCurrentDifficultyAt(p), EntitySpawnReason.EVENT, datos);
		}
		if (tipo.arma != null) {
			m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(tipo.arma));
		}
		if (tipo.casco) {
			ItemStack casco = new ItemStack(Items.GOLDEN_HELMET);
			casco.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
			m.setItemSlot(EquipmentSlot.HEAD, casco);
		}
		for (EquipmentSlot hueco : EquipmentSlot.values()) {
			m.setDropChance(hueco, 0);
		}
		m.setCanPickUpLoot(false);
		m.setPersistenceRequired();
		m.addTag(ETIQUETA);
		return m;
	}

	/** Al mundo. Si se guardara, al volver a cargarse se descartaría. */
	static void soltar(ServerLevel nivel, Mob m) {
		PROPIOS.add(m);
		nivel.addFreshEntity(m);
	}

	/** Con su barra de vida y repartiendo el premio entre quienes ayuden. */
	static void soltar(Vivo v) {
		soltar((ServerLevel) v.mob.level(), v.mob);
		VIVOS.put(v.mob, v);
	}

	private static void reforzar(Mob m) {
		por(m, Attributes.MAX_HEALTH, VIDA);
		por(m, Attributes.ATTACK_DAMAGE, FUERZA);
		por(m, Attributes.SCALE, TAMANO);
		AttributeInstance vista = m.getAttribute(Attributes.FOLLOW_RANGE);
		if (vista != null) {
			vista.setBaseValue(48);
		}
		m.setHealth(m.getMaxHealth());
	}

	private static void por(Mob m, Holder<Attribute> que, double cuanto) {
		AttributeInstance a = m.getAttribute(que);
		if (a != null) {
			a.setBaseValue(a.getBaseValue() * cuanto);
		}
	}

	// --- Mientras está ------------------------------------------------------------------------------------------

	private static void seguir(Vivo v, int t) {
		Mob m = v.mob;
		if (m.isRemoved() || !m.isAlive()) {
			quitar(v);
			return;
		}
		ServerLevel nivel = (ServerLevel) m.level();
		List<ServerPlayer> cerca = nivel.players().stream().filter(j -> j.closerThan(m, PERDIDO) && !j.isSpectator()).toList();
		if (cerca.isEmpty() || !v.sigue(nivel, cerca, t) || Proteccion.ciudad(m)) {
			nivel.sendParticles(ParticleTypes.POOF, m.getX(), m.getY() + 1, m.getZ(), 20, 0.4, 0.7, 0.4, 0.02);
			quitar(v);
			m.discard();
			return;
		}
		v.barra.setProgress(Math.clamp(m.getHealth() / m.getMaxHealth(), 0, 1));
		for (ServerPlayer j : nivel.players()) {
			if (Sesion.iniciada(j) && !Juegos.juega(j) && j.closerThan(m, BARRA)) {
				v.barra.addPlayer(j);
			} else {
				v.barra.removePlayer(j);
			}
		}
	}

	private static void quitar(Vivo v) {
		VIVOS.remove(v.mob);
		v.barra.removeAllPlayers();
	}

	private static void vencido(Vivo v) {
		quitar(v);
		v.premiar((ServerLevel) v.mob.level());
	}

	/** Al parar el servidor. */
	public static void retirar() {
		List.copyOf(VIVOS.values()).forEach(v -> {
			quitar(v);
			v.mob.discard();
		});
	}
}
