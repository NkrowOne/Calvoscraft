package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Mandamas;
import gg.calvos.craft.juego.PlanoMazmorras.Mazmorra;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.RotuloPayload;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * El jefe que guarda la última planta de cada mazmorra. Es uno de los {@link Cabecillas}, con más vida cuantos más lo atacan y dos golpes que avisa antes:
 * una onda por el suelo, que se salta, y un derrumbe, del que hay que apartarse. Se va si se queda solo.
 */
public final class JefeMazmorra {
	static final int PAGA = 450;
	static final String MOTIVO = "Jefes de mazmorra";
	private static final int SEGUNDO = 20;
	/** Días que tarda en volver una vez vencido, y los que han de pasar para que alguien vuelva a cobrar en la misma mazmorra. */
	private static final int VUELVE = 7, MES = 30;
	/** Segundos en la última planta antes de que aparezca, para no coincidir con el aviso del lugar, y los que se espera si no hay sitio. */
	private static final int ESPERA = 10, REINTENTO = 5;
	/** A cuántos bloques aparece como poco y como mucho, lo que se aparta de la escalera y cuántos caminos se prueban cada vez. */
	private static final int CERCA = 12, LEJOS = 44, ESCALERA = 4, CAMINOS = 4;
	/** Desde dónde se cuenta a quien lo ataca, cuánto se aleja de su sitio, y los segundos que aguanta sin nadie. */
	private static final int LUCHA = 40, CORREA = 32, SOLO = 20;
	private static final double VIDA = 180, POR_CADA_UNO = 0.55;
	private static final int MUCHOS = 6;
	/** Cuánto daño hay que haberle hecho para cobrar. */
	private static final float AYUDA = 25;
	/** Lo que dura cada aviso y lo que descansa entre dos golpes. */
	private static final int AVISO = 28, DESCANSO = 6 * SEGUNDO;
	/** Lo que sigue parado después de cada uno, mientras se incorpora, y lo que tarda en presentarse. */
	private static final int REPONE = 10, PRESENTA = 2 * SEGUNDO;
	private static final float GOLPE = 8;
	private static final double DERRUMBE = 2.6, ONDA = 11;
	private static final int A_LA_VISTA = 5 * SEGUNDO;
	private static final ResourceKey<LootTable> BOTIN = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "jefe_mazmorra"));
	private static final String CLASE = "Jefe de la mazmorra";

	/** @param figura la de {@link Mandamas}; @param dano lo que pega sin contar el arma; @param tamano el justo para caber en un pasillo */
	private record Quien(Cabecillas.Tipo tipo, String figura, double dano, double tamano, String frase) {
	}

	/** Ninguno puede convertirse en otra criatura: el jefe se perdería. */
	private static final List<Quien> QUIENES = List.of(
		new Quien(new Cabecillas.Tipo(EntityTypes.WITHER_SKELETON, CLASE, PAGA, Items.IRON_SWORD, false, List.of("El Casero")), "casero", 4, 1.2, "Tres siglos sin pagar el alquiler. Hoy cobro."),
		new Quien(new Cabecillas.Tipo(EntityTypes.SKELETON, CLASE, PAGA, Items.IRON_SWORD, true, List.of("La Presidenta")), "presidenta", 5, 1.4, "Esta visita no se ha votado en la junta."),
		new Quien(new Cabecillas.Tipo(EntityTypes.VINDICATOR, CLASE, PAGA, Items.IRON_AXE, false, List.of("El Portero")), "portero", 2, 1.4, "Con esas botas no entras.")
	);

	private static final Map<Mazmorra, Jefe> JEFES = new IdentityHashMap<>();
	/** Segundos que lleva alguien en cada última planta. */
	private static final Map<Mazmorra, Integer> ESPERAN = new IdentityHashMap<>();

	private JefeMazmorra() {
	}

	public static void registrar() {
		// Solo le hacen daño los jugadores: ni la lava, ni una pared, ni las demás criaturas.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victima, por, dano) ->
			JEFES.isEmpty() || por.getEntity() instanceof ServerPlayer || por.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || JEFES.values().stream().noneMatch(v -> v.mob == victima));
	}

	// --- Cuándo -------------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer s) {
		if (!JEFES.isEmpty()) {
			JEFES.values().removeIf(v -> v.mob.isRemoved() || !v.mob.isAlive());
			// Al golpear, una armadura con espinas puede vencerlo.
			List.copyOf(JEFES.values()).forEach(v -> v.atacar(s.overworld()));
		}
		if (s.getTickCount() % SEGUNDO != 0) {
			return;
		}
		ServerLevel nivel = s.overworld();
		Map<Mazmorra, List<ServerPlayer>> hay = new IdentityHashMap<>();
		for (ServerPlayer j : nivel.players()) {
			Mazmorra m = Explora.fuera(j) ? PlanoMazmorras.aqui(nivel, j.blockPosition()) : null;
			if (m != null) {
				hay.computeIfAbsent(m, k -> new ArrayList<>()).add(j);
			}
		}
		ESPERAN.keySet().retainAll(hay.keySet());
		hay.forEach((m, quienes) -> {
			if (toca(nivel, m, quienes) && ESPERAN.merge(m, 1, Integer::sum) >= ESPERA) {
				ESPERAN.put(m, ESPERA - REINTENTO);
				aparecer(nivel, m, quienes);
			}
		});
	}

	/** Si está en casa y hay alguien que pueda cobrar por vencerlo: si no, se le espera para otro. */
	private static boolean toca(ServerLevel nivel, Mazmorra m, List<ServerPlayer> hay) {
		return !JEFES.containsKey(m) && nivel.getDifficulty() != Difficulty.PEACEFUL && (m.vencido == 0 || Economia.hoy() - m.vencido >= VUELVE)
			&& hay.stream().anyMatch(j -> cobraria(j.getUUID(), m));
	}

	/** Un jefe al día, y el de cada mazmorra, una vez al mes. */
	private static boolean cobraria(UUID id, Mazmorra m) {
		Map<String, Long> jefes = Parcelas.cuenta(id).jefes;
		Long ultimo = jefes.get(m.clave());
		return !jefes.containsValue(Economia.hoy()) && (ultimo == null || Economia.hoy() - ultimo >= MES);
	}

	// --- Dónde --------------------------------------------------------------------------------------------------

	/** Los sitios que se pueden probar: el centro de cada sala, primero las grandes. En las de antes, puntos al azar de la misma planta. */
	private static List<BlockPos> sitios(ServerLevel nivel, Mazmorra m, ServerPlayer j) {
		List<BlockPos> l = new ArrayList<>();
		if (m.ultima.length == 0) {
			RandomSource azar = nivel.getRandom();
			for (int i = 0; i < 40; i++) {
				double a = azar.nextDouble() * Math.PI * 2, r = CERCA + azar.nextDouble() * (LEJOS - CERCA) * 0.7;
				BlockPos p = new BlockPos((int) (j.getX() + Math.sin(a) * r), m.fondo, (int) (j.getZ() + Math.cos(a) * r));
				if (nivel.isLoaded(p) && Cabecillas.vale(nivel, p, 3) && PlanoMazmorras.revestida(nivel, p)) {
					l.add(p);
				}
			}
			return l;
		}
		List<int[]> salas = new ArrayList<>();
		for (int i = 0; i < m.ultima.length; i += 6) {
			salas.add(new int[] {m.x + (m.ultima[i] + m.ultima[i + 3]) / 2, m.z + (m.ultima[i + 2] + m.ultima[i + 5]) / 2, m.ultima[i + 3] - m.ultima[i]});
		}
		Collections.shuffle(salas);
		salas.sort(Comparator.comparingInt(x -> -x[2]));
		for (int[] x : salas) {
			for (int[] d : new int[][] {{0, 0}, {3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
				BlockPos p = new BlockPos(x[0] + d[0], m.fondo, x[1] + d[1]);
				if (nivel.isLoaded(p) && Cabecillas.vale(nivel, p, 3)) {
					l.add(p);
					break;
				}
			}
		}
		return l;
	}

	private static void aparecer(ServerLevel nivel, Mazmorra m, List<ServerPlayer> hay) {
		Quien quien = QUIENES.get(Math.floorMod(m.x * 31 + m.z + (int) Economia.hoy() / VUELVE, QUIENES.size()));
		int caminos = 0;
		for (BlockPos p : sitios(nivel, m, hay.getFirst())) {
			ServerPlayer j = nivel.getNearestPlayer(p.getX(), p.getY(), p.getZ(), LEJOS, x -> hay.contains(x)) instanceof ServerPlayer x ? x : null;
			if (j == null || j.distanceToSqr(Vec3.atBottomCenterOf(p)) < CERCA * CERCA || m.escalera(p, ESCALERA) || Bases.hay(nivel, p.getX(), p.getZ()) && !Bases.comun(nivel, p) || caminos++ >= CAMINOS) {
				continue;
			}
			Mob mob = Cabecillas.crear(nivel, quien.tipo, p);
			poner(mob, Attributes.MAX_HEALTH, VIDA);
			poner(mob, Attributes.ATTACK_DAMAGE, quien.dano);
			poner(mob, Attributes.SCALE, quien.tamano);
			poner(mob, Attributes.KNOCKBACK_RESISTANCE, 0.8);
			poner(mob, Attributes.FOLLOW_RANGE, LEJOS);
			mob.setHealth(mob.getMaxHealth());
			mob.setOnGround(true); // Sin pisar el suelo no busca caminos.
			mob.getNavigation().setMaxVisitedNodesMultiplier(4); // Las salas son grandes: con lo de siempre se queda contra la pared de al lado.
			Path camino = nivel.noCollision(mob) ? mob.getNavigation().createPath(j.blockPosition(), 2) : null;
			if (camino == null || !camino.canReach()) {
				mob.discard();
				continue;
			}
			String nombre = quien.tipo.nombres().getFirst();
			mob.setCustomName(Texto.de("&c&l" + nombre));
			mob.setCustomNameVisible(true);
			mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, MobEffectInstance.INFINITE_DURATION, 0, false, false));
			mob.setHomeTo(p, CORREA);
			mob.setTarget(j);
			Jefe jefe = new Jefe(mob, new Mandamas(nivel, quien.figura, mob, true, "ataca"), quien, nombre, m, p);
			Cabecillas.soltar(jefe);
			JEFES.put(m, jefe);
			nivel.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 1.2, p.getZ() + 0.5, 60, 0.5, 1, 0.5, 0.02);
			CalvosCraft.LOG.info("{} aparece en {}, en la mazmorra de {} {}", nombre, p.toShortString(), m.x, m.z);
			return;
		}
	}

	private static void poner(Mob m, Holder<Attribute> que, double cuanto) {
		if (m.getAttribute(que) != null) {
			m.getAttribute(que).setBaseValue(cuanto);
		}
	}

	// --- El jefe ------------------------------------------------------------------------------------------------

	private static final class Jefe extends Cabecillas.Vivo {
		final Mandamas figura;
		final Quien quien;
		final Mazmorra donde;
		final BlockPos sitio;
		private final Set<UUID> presentado = new HashSet<>();
		private int vistos = 1, solo, turno, descanso = DESCANSO / 2;
		/** Los tics que lleva avisando, o -1. */
		private int aviso = -1;
		/** Si lo que avisa es el derrumbe, y dónde va a caer. */
		private boolean derrumbe;
		private Vec3 blanco = Vec3.ZERO;
		/** De dónde sale la onda, o null, y hasta dónde ha llegado. */
		private Vec3 onda;
		private double radio;

		Jefe(Mob mob, Mandamas figura, Quien quien, String nombre, Mazmorra donde, BlockPos sitio) {
			super(mob, quien.tipo, nombre, Integer.MAX_VALUE);
			this.figura = figura;
			this.quien = quien;
			this.donde = donde;
			this.sitio = sitio;
		}

		private boolean lucha(ServerPlayer j) {
			return Presa.vale(j) && j.closerThan(this.mob, LUCHA) && Math.abs(j.getY() - this.donde.fondo) < LUCHA / 2.0;
		}

		@Override
		boolean sigue(ServerLevel nivel, List<ServerPlayer> cerca, int t) {
			List<ServerPlayer> luchan = cerca.stream().filter(this::lucha).toList();
			this.solo = luchan.isEmpty() ? this.solo + 1 : 0;
			if (this.solo > SOLO) {
				return false;
			}
			for (ServerPlayer j : luchan) {
				if (this.presentado.isEmpty()) {
					this.figura.haz("presenta", PRESENTA);
				}
				if (this.presentado.add(j.getUUID())) {
					presentar(j, this.nombre, this.quien.frase);
				}
				// El ruido de la pelea haría venir a un Warden, que no se puede vencer a la vez.
				j.getWardenSpawnTracker().setWarningLevel(0);
			}
			int n = Math.min(MUCHOS, luchan.size());
			if (n > this.vistos) {
				float parte = this.mob.getHealth() / this.mob.getMaxHealth();
				this.vistos = n;
				poner(this.mob, Attributes.MAX_HEALTH, VIDA * (1 + POR_CADA_UNO * (n - 1)));
				this.mob.setHealth(this.mob.getMaxHealth() * parte);
			}
			this.salud = this.mob.getHealth();
			if (this.sitio.distToCenterSqr(this.mob.position()) > CORREA * CORREA) {
				nivel.sendParticles(ParticleTypes.POOF, this.mob.getX(), this.mob.getY() + 1, this.mob.getZ(), 20, 0.4, 0.7, 0.4, 0.02);
				this.mob.teleportTo(this.sitio.getX() + 0.5, this.sitio.getY(), this.sitio.getZ() + 0.5);
			}
			if (this.objetivo() == null) {
				luchan.stream().min(Comparator.comparingDouble(j -> j.distanceToSqr(this.mob))).ifPresent(this.mob::setTarget);
			}
			return true;
		}

		private ServerPlayer objetivo() {
			return this.mob.getTarget() instanceof ServerPlayer j && this.lucha(j) ? j : null;
		}

		private void suena(SoundEvent cual, float fuerza, float tono) {
			this.mob.level().playSound(null, this.mob.blockPosition(), cual, SoundSource.HOSTILE, fuerza, tono);
		}

		/** En cada tic. */
		void atacar(ServerLevel nivel) {
			if (this.onda != null) {
				this.avanzar(nivel);
			}
			ServerPlayer j = this.objetivo();
			if (this.aviso < 0) {
				if (j != null && --this.descanso <= 0) {
					// A quien no alcanza andando no le sirve de nada: el techo cae igual.
					this.derrumbe = this.turno++ % 2 == 1 || j.distanceTo(this.mob) > ONDA - 2 || !this.mob.hasLineOfSight(j);
					this.blanco = j.position();
					this.aviso = 0;
					this.figura.haz(this.derrumbe ? "derrumbe" : "onda", AVISO + REPONE);
					this.suena(this.derrumbe ? SoundEvents.DEEPSLATE_BREAK : SoundEvents.RAVAGER_ROAR, 1.6F, 0.6F);
				}
				return;
			}
			this.aviso++;
			if (this.derrumbe && j != null && this.aviso < AVISO - 10) {
				this.blanco = j.position();
			}
			Presa.circulo(nivel, this.derrumbe ? this.blanco : this.mob.position(), this.derrumbe ? DERRUMBE : 1.6, this.aviso);
			if (this.aviso < AVISO) {
				return;
			}
			this.aviso = -1;
			this.descanso = this.mob.getHealth() < this.mob.getMaxHealth() / 2 ? DESCANSO * 2 / 3 : DESCANSO;
			if (this.derrumbe) {
				this.caer(nivel);
			} else {
				this.onda = this.mob.position();
				this.radio = 1.5;
				this.suena(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.6F, 0.7F);
			}
		}

		/** Se desprende el techo sobre el círculo. */
		private void caer(ServerLevel nivel) {
			Vec3 c = this.blanco;
			nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLED_DEEPSLATE.defaultBlockState()), c.x, c.y + 1.8, c.z, 160, DERRUMBE / 2, 1, DERRUMBE / 2, 0.05);
			nivel.playSound(null, BlockPos.containing(c), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.8F, 0.6F);
			for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, new AABB(c, c).inflate(DERRUMBE, 2, DERRUMBE), Presa::vale)) {
				if (Math.hypot(j.getX() - c.x, j.getZ() - c.z) <= DERRUMBE) {
					j.hurtServer(nivel, this.mob.damageSources().mobAttack(this.mob), GOLPE);
				}
			}
		}

		private void avanzar(ServerLevel nivel) {
			this.radio += 0.5;
			if (this.radio > ONDA) {
				this.onda = null;
				return;
			}
			int puntos = (int) (this.radio * 5);
			for (int i = 0; i < puntos; i++) {
				double a = Math.PI * 2 * i / puntos;
				Vec3 p = this.onda.add(Math.cos(a) * this.radio, 0.15, Math.sin(a) * this.radio);
				BlockPos b = BlockPos.containing(p);
				if (nivel.getBlockState(b).getCollisionShape(nivel, b).isEmpty() && !nivel.getBlockState(b.below()).isAir()) {
					nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, nivel.getBlockState(b.below())), p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0.1);
				}
			}
			for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, new AABB(this.onda, this.onda).inflate(this.radio + 1, 1.5, this.radio + 1), Presa::vale)) {
				Vec3 va = j.position().subtract(this.onda).multiply(1, 0, 1);
				if (j.onGround() && Math.abs(va.length() - this.radio) < 0.7 && this.mob.hasLineOfSight(j) && j.hurtServer(nivel, this.mob.damageSources().mobAttack(this.mob), GOLPE)) {
					Vec3 empuja = va.normalize().scale(0.6);
					j.setDeltaMovement(empuja.x, 0.5, empuja.z);
					j.syncVelocity = true;
				}
			}
		}

		@Override
		void premiar(ServerLevel nivel) {
			JEFES.remove(this.donde);
			this.donde.vencido = Economia.hoy();
			PlanoMazmorras.guardar();
			this.danos.forEach((id, dano) -> {
				ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(id);
				if (j != null && !j.isCreative() && dano >= AYUDA) {
					pagar(nivel, j, this);
				}
			});
		}
	}

	private static void presentar(ServerPlayer j, String nombre, String frase) {
		String titulo = "&6&l" + nombre, debajo = "&f«" + frase + "»";
		if (ServerPlayNetworking.canSend(j, RotuloPayload.TYPE)) {
			ServerPlayNetworking.send(j, new RotuloPayload("salvaje", "Mazmorra", titulo, debajo, 5, 60, 15));
		} else {
			Juegos.titulo(j, titulo, debajo, 5, 60, 15);
		}
		Misiones.sonar(j, SoundEvents.PILLAGER_CELEBRATE, 0.8F, 0.6F);
	}

	private static void pagar(ServerLevel nivel, ServerPlayer j, Jefe v) {
		UUID id = j.getUUID();
		long hoy = Economia.hoy();
		if (!cobraria(id, v.donde)) {
			j.sendSystemMessage(Texto.de("&aHas ayudado a vencer a &l" + v.nombre + "&a. &f" + (Parcelas.cuenta(id).jefes.containsValue(hoy) ? "Mañana podrás cobrar por otro jefe" : "Ya cobraste en esta mazmorra hace poco")), true);
			return;
		}
		Parcelas.cambiar(id, c -> {
			c.jefes.values().removeIf(d -> hoy - d >= MES);
			c.jefes.put(v.donde.clave(), hoy);
			c.monedas += PAGA;
			Parcelas.anotar(MOTIVO, PAGA);
		});
		nivel.getServer().reloadableRegistries().getLootTable(BOTIN)
			.getRandomItems(new LootParams.Builder(nivel).withParameter(LootContextParams.ORIGIN, v.mob.position()).create(LootContextParamSets.CHEST))
			.forEach((ItemStack premio) -> Baul.entregar(j, premio));
		Misiones.sonar(j, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.45F, 1.1F);
		String dice = "Recibes también su botín.";
		if (!Peticiones.avisar(j, new AvisoPayload("jefe", "monedas", "Has vencido al jefe", v.nombre, "+¤" + PAGA, dice, A_LA_VISTA))) {
			LogroDeSerie.mostrar(j, new ItemStack(Items.IRON_SWORD), "Has vencido a " + v.nombre);
			j.sendSystemMessage(Texto.aviso("&aHas vencido a &l" + v.nombre + "&a: &e+¤" + PAGA + "&f. " + dice));
		}
		CalvosCraft.LOG.info("{} vence a {} en la mazmorra de {} {}", j.getGameProfile().name(), v.nombre, v.donde.x, v.donde.z);
	}

	/** Para probarlo: que vuelva ya el de la mazmorra en la que está. @return si está en una última planta */
	static boolean llamar(ServerPlayer j) {
		Mazmorra m = PlanoMazmorras.aqui(j.level(), j.blockPosition());
		if (m != null) {
			m.vencido = 0;
			ESPERAN.put(m, ESPERA);
			Parcelas.cambiar(j.getUUID(), c -> c.jefes.clear());
			PlanoMazmorras.guardar();
		}
		return m != null;
	}
}
