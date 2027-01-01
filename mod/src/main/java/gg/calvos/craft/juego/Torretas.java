package gg.calvos.craft.juego;

import gg.calvos.craft.red.AsedioPayload;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Las torretas de las bases: disparan flechas a los monstruos y a los intrusos que están dentro de la zona. A un jugador se le avisa antes. */
public final class Torretas {
	private static final int ALCANCE = 16;
	private static final int CADA = 10, RECARGA = 40, AVISO = 3 * 20, OLVIDO = 10 * 20, REPETIR = 2 * 20;
	/** Lo que sigue contando como ataque desde el último disparo. */
	private static final int DURA_ATAQUE = 6 * 20;
	private static final float VELOCIDAD = 2.5F, DANO = 4;
	/** Más arriba o más abajo no llega a girar. */
	private static final double INCLINACION = 1.6;

	/** Alguien que está donde no debe. */
	private static final class Intruso {
		int desde, ultima, dicho;
	}

	private static final Map<Bases.Base, Map<UUID, Intruso>> INTRUSOS = new HashMap<>();
	private record Ataque(String quien, int ultimo) {
	}

	/** El último disparo a un jugador en cada base. */
	private static final Map<Bases.Base, Ataque> ATAQUES = new HashMap<>();
	private static final Map<BlockPos, Integer> DISPAROS = new HashMap<>();

	private Torretas() {
	}

	static void olvidar(Bases.Base b) {
		INTRUSOS.remove(b);
		ATAQUES.remove(b);
		Asedio.olvidar(b);
		b.torretas.forEach(t -> DISPAROS.remove(t.sitio()));
	}

	/** Un jugador sí deja su tumba. */
	public static boolean sinBotin(LivingEntity e, DamageSource fuente) {
		return e instanceof Mob && fuente.getDirectEntity() instanceof Flecha;
	}

	static String deQuien(Bases.Base b) {
		return "&fBase protegida de &6" + Parcelas.nombre(b.dueno);
	}

	static void aviso(ServerPlayer j, Bases.Base b) {
		j.sendSystemMessage(Texto.de(deQuien(b)), true);
	}

	static void tick(ServerLevel nivel) {
		int t = nivel.getServer().getTickCount();
		if (t % CADA != 0) {
			return;
		}
		for (Bases.Base b : Bases.todas()) {
			if (!b.torretas.isEmpty() && nivel.isPositionEntityTicking(b.sitio())) {
				vigilar(nivel, b, t);
			}
		}
	}

	private static void vigilar(ServerLevel nivel, Bases.Base b, int t) {
		Map<UUID, Intruso> vistos = INTRUSOS.computeIfAbsent(b, k -> new HashMap<>());
		vistos.values().removeIf(i -> t - i.ultima > OLVIDO);
		if (Bases.de(b.dueno).flechas <= 0) {
			return;
		}
		for (Bases.Torreta torreta : b.torretas) {
			BlockPos p = torreta.sitio();
			if (torreta.modo == Bases.Modo.NADIE || !nivel.isPositionEntityTicking(p)) {
				continue;
			}
			Vec3 eje = Vec3.atBottomCenterOf(p).add(0, PiezaBase.EJE + 0.15, 0);
			List<LivingEntity> cerca = nivel.getEntitiesOfClass(LivingEntity.class, new AABB(eje, eje).inflate(ALCANCE), e -> e.distanceToSqr(eje) <= ALCANCE * ALCANCE && esBlanco(b, torreta, e));
			cerca.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eje)));
			for (LivingEntity e : cerca) {
				Vec3 punto = punto(nivel, eje, e);
				if (punto == null) {
					continue;
				}
				if (e instanceof ServerPlayer j && !avisado(vistos, b, j, t)) {
					mirar(p, eje, punto); // Que se vea a quién apunta mientras avisa.
					continue;
				}
				mirar(p, eje, punto);
				if (t - DISPAROS.getOrDefault(p, -RECARGA) >= RECARGA && Bases.gastarFlecha(b)) {
					DISPAROS.put(p, t);
					disparar(nivel, b, torreta, eje, punto, e);
					if (e instanceof ServerPlayer j && ATAQUES.put(b, new Ataque(j.getGameProfile().name(), t)) == null) {
						Asedio.empieza(b, AsedioPayload.Que.INTRUSO, j);
					}
				}
				break;
			}
		}
	}

	/** Las bases en las que las torretas están disparando a un jugador. Si además la piratean, eso va antes. */
	static void alarmas(Map<Bases.Base, Asedio.Estado> todas, int t) {
		ATAQUES.values().removeIf(a -> t - a.ultimo > DURA_ATAQUE);
		ATAQUES.forEach((b, a) -> todas.putIfAbsent(b, new Asedio.Estado(b, AsedioPayload.Que.INTRUSO, a.quien, 0, 0, 0)));
	}

	private static boolean esBlanco(Bases.Base b, Bases.Torreta t, Entity e) {
		if (!e.isAlive() || !b.dentro(e.getBlockX(), e.getBlockZ())) {
			return false;
		}
		if (e instanceof ServerPlayer j) {
			return t.modo.intrusos() && !Pirateo.abierta(b) && !j.isCreative() && !j.isSpectator() && Sesion.iniciada(j) && !Proteccion.libre(j) && !Bases.permite(b, j);
		}
		return t.modo.monstruos() && e instanceof Enemy && !e.hasCustomName() && !(e instanceof WitherBoss) && !(e instanceof Presa) && !(e instanceof NeutralMob n && !n.isAngry());
	}

	/** @return si ya ha tenido tiempo de marcharse */
	private static boolean avisado(Map<UUID, Intruso> vistos, Bases.Base b, ServerPlayer j, int t) {
		Intruso i = vistos.get(j.getUUID());
		if (i == null) {
			i = new Intruso();
			i.desde = t;
			i.dicho = t - REPETIR;
			vistos.put(j.getUUID(), i);
		}
		i.ultima = t;
		boolean ya = t - i.desde >= AVISO;
		if (t - i.dicho >= REPETIR) {
			i.dicho = t;
			j.sendSystemMessage(Texto.de("&cBase protegida de &6" + Parcelas.nombre(b.dueno) + "&c. " + (ya ? "Sal de aquí: las torretas te disparan" : "Vete o las torretas dispararán")), true);
			if (!ya) {
				j.level().playSound(null, j.blockPosition(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.BLOCKS, 1, 0.8F);
			}
		}
		return ya;
	}

	/** Dónde se le puede acertar: a la cabeza o al cuerpo, sin nada en medio; o null. */
	private static Vec3 punto(ServerLevel nivel, Vec3 eje, LivingEntity e) {
		for (double alto : new double[] {0.5, 0.9}) {
			Vec3 a = new Vec3(e.getX(), e.getY(alto), e.getZ()), d = a.subtract(eje);
			if (Math.abs(d.y) <= d.horizontalDistance() * INCLINACION
				&& nivel.clip(new ClipContext(boca(eje, d), a, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS) {
				return a;
			}
		}
		return null;
	}

	/** Donde sale la flecha: ya fuera de los bloques de la torreta, pero sin pasar de quien está pegado a ella. */
	private static Vec3 boca(Vec3 eje, Vec3 d) {
		double lejos = d.horizontalDistance();
		return eje.add(d.scale(Math.min(0.8, lejos * 0.6) / lejos));
	}

	private static void mirar(BlockPos p, Vec3 eje, Vec3 a) {
		Vec3 d = a.subtract(eje);
		PiezaBase.apuntar(p, (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	private static void disparar(ServerLevel nivel, Bases.Base b, Bases.Torreta t, Vec3 eje, Vec3 a, LivingEntity blanco) {
		Vec3 d = a.subtract(eje), sale = boca(eje, d);
		Flecha f = new Flecha(nivel, b, t);
		f.setPos(sale);
		double tarda = d.length() / VELOCIDAD;
		f.shoot(d.x, d.y + 0.025 * tarda * tarda, d.z, VELOCIDAD, 0.5F);
		nivel.playSound(null, BlockPos.containing(eje), SoundEvents.CROSSBOW_SHOOT, SoundSource.BLOCKS, 0.8F, 1.1F);
		if (blanco.getBoundingBox().inflate(0.3).contains(sale)) {
			f.acertar(blanco); // Está pegado a la torreta: la flecha nacería ya dentro de él.
			f.discard();
		} else {
			nivel.addFreshEntity(f);
		}
	}

	/** Solo hiere a quien la torreta puede disparar, no se recoge y dura tres segundos. */
	static final class Flecha extends Arrow {
		private static final int DURA = 60;
		private final Bases.Base base;
		private final Bases.Torreta torreta;

		private Flecha(ServerLevel nivel, Bases.Base base, Bases.Torreta torreta) {
			super(EntityTypes.ARROW, nivel);
			this.base = base;
			this.torreta = torreta;
			this.pickup = Pickup.DISALLOWED;
			this.setBaseDamage(DANO / VELOCIDAD);
			this.setCustomName(Component.literal("una torreta de " + Parcelas.nombre(base.dueno)));
		}

		void acertar(LivingEntity e) {
			this.onHitEntity(new EntityHitResult(e));
		}

		@Override
		public void tick() {
			super.tick();
			if (this.tickCount > DURA) {
				this.discard();
			}
		}

		@Override
		protected boolean canHitEntity(Entity e) {
			return esBlanco(this.base, this.torreta, e) && super.canHitEntity(e);
		}

		/** Si antes le había pegado un jugador, la victoria no cuenta para él: sin esto, bastaría un golpe para cobrar por lo que hace la torreta. */
		@Override
		protected void onHitEntity(EntityHitResult golpe) {
			if (golpe.getEntity() instanceof Mob m && m.getHealth() <= DANO + 1) {
				m.setLastHurtByMob(null);
				m.setLastHurtByPlayer((Player) null, 0);
			}
			super.onHitEntity(golpe);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}
}
