package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.ciudad.Fiera;
import gg.calvos.craft.ciudad.Fiera.Especie;
import gg.calvos.craft.ciudad.Fiera.Gesto;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Una criatura gigante de la noche de caza ({@link Caza}): la de verdad, que no se ve. Su aspecto es una {@link Fiera} que la sigue.
 * Cada una avisa antes de atacar y tiene su manera de vencerla: apartarse de la araña, que el jabalí choque y saltar los golpes de la tortuga.
 */
final class Presa extends PathfinderMob implements Enemy {
	static final String CRIA = "cc_cria";
	private static final int SEGUNDO = 20;
	/** Lo que ve, hasta dónde se aleja de su sitio y desde dónde se ve su barra. */
	private static final double VISTA = 30, CORREA = 48, BARRA = 44;
	private static final int MUCHOS = 10;
	private static final float MORDISCO = 7, GOLPE = 9;
	/** Lo que recibe mientras está aturdida o escondida. */
	private static final float ATURDIDA = 1.5F, CUBIERTA = 0.15F;
	/** Con cuánto se cuenta que alguien ha ayudado. */
	private static final float AYUDA = 10;
	/** Lo que tarda el Peñasco en meterse en el caparazón. Ahí dentro, el suelo retumba a los treinta tics, y otra vez cada cuarenta. */
	private static final int METIDA = 18, RETUMBA = 30, CADA = 40;
	/** Del centro del Cerril a la punta del hocico, que es con lo que choca, y la mitad de lo que mide su frente. */
	private static final double HOCICO = 3.9, FRENTE = 0.6;
	/** De su costado a quien ataca: desde dónde no se acerca más, porque ya lo tiene delante del hocico, y desde dónde muerde. */
	private static final double JUNTO = 2.3, MUERDE = 2.8;
	/** Lo que corre al embestir, y lo que tarda en verse dónde está: la pantalla va por detrás. */
	private static final double VELOZ = 0.82;
	private static final int RETRASO = 2;

	private enum Hace {
		SUELTA, MUERDE, PREPARA, SALTO, EMBISTE, GOLPEA, GIRA, ESCONDE, MAREO, RUGE, REMATA
	}

	/** @param abre en qué tic abre la boca @param cae en cuál cae de nuevo sobre las patas, o cero si no las levanta @param acaba cuánto dura */
	private record Rugido(int abre, int cae, int acaba, SoundEvent suena) {
		static Rugido de(Especie cual) {
			return switch (cual) {
				case ARANA -> new Rugido(9, 27, 36, SoundEvents.SPIDER_DEATH);
				case JABALI -> new Rugido(9, 27, 35, SoundEvents.HOGLIN_ANGRY);
				case TORTUGA -> new Rugido(10, 0, 39, SoundEvents.RAVAGER_ROAR);
			};
		}
	}

	/** Una onda que avanza por el suelo. */
	private static final class Onda {
		final Vec3 centro;
		double radio = 2;

		Onda(Vec3 centro) {
			this.centro = centro;
		}
	}

	final Especie especie;
	final BlockPos guarida;
	private final Fiera figura;
	private final ServerBossEvent barra;
	private final Caza.Ficha ficha;
	private final Set<UUID> presentada = new HashSet<>();
	private final List<Onda> ondas = new ArrayList<>();
	private final Set<UUID> tocados = new HashSet<>();
	private Hace hace = Hace.SUELTA;
	private int t, desde, espera = 3 * SEGUNDO, muerde, turno, vistos = 1, sola, alto, seguidas, escondidas, topa, remata, despues;
	/** Si el ataque que prepara es lanzar algo; si ya ha llamado a sus crías; si va a rugir, y si ya lo ha hecho al enfadarse. */
	private boolean tira, crias, ruge, rugido;
	private ServerPlayer objetivo;
	private Vec3 rumbo = Vec3.ZERO, blanco = Vec3.ZERO;

	/** @param ficha lo que ya se ha avanzado con ella, si no es la primera vez que aparece esta noche */
	Presa(ServerLevel nivel, Especie especie, BlockPos guarida, Caza.Ficha ficha) {
		super(EntityTypes.RAVAGER, nivel);
		this.especie = especie;
		this.guarida = guarida;
		this.ficha = ficha;
		this.poner(Attributes.SCALE, especie.tamano());
		this.poner(Attributes.MAX_HEALTH, this.vida(1));
		this.poner(Attributes.MOVEMENT_SPEED, especie == Especie.TORTUGA ? 0.21 : especie == Especie.ARANA ? 0.34 : 0.31);
		this.poner(Attributes.KNOCKBACK_RESISTANCE, 1);
		this.poner(Attributes.STEP_HEIGHT, 1.6);
		this.poner(Attributes.FOLLOW_RANGE, 48);
		this.poner(Attributes.JUMP_STRENGTH, 0.5);
		this.setHealth(this.getMaxHealth() * ficha.salud);
		this.setInvisible(true);
		this.setPersistenceRequired();
		this.snapTo(guarida.getX() + 0.5, guarida.getY(), guarida.getZ() + 0.5, nivel.getRandom().nextFloat() * 360, 0);
		this.barra = new ServerBossEvent(UUID.randomUUID(), Texto.de("&f&l" + especie.nombre), switch (especie) {
			case ARANA -> BossEvent.BossBarColor.YELLOW;
			case JABALI -> BossEvent.BossBarColor.RED;
			case TORTUGA -> BossEvent.BossBarColor.GREEN;
		}, BossEvent.BossBarOverlay.NOTCHED_6);
		Vida.pasajera(nivel, this);
		this.figura = new Fiera(nivel, especie, this);
	}

	private void poner(Holder<Attribute> que, double cuanto) {
		this.getAttribute(que).setBaseValue(cuanto);
	}

	/** @param n cuántos la atacan */
	private double vida(int n) {
		return (this.especie == Especie.ARANA ? 320 : this.especie == Especie.JABALI ? 380 : 420) * (1 + 0.55 * (n - 1));
	}

	/** Quienes la han herido de verdad o han recibido alguno de sus golpes. */
	private Set<UUID> cazadores() {
		Set<UUID> todos = new HashSet<>(this.ficha.heridos);
		todos.retainAll(this.ficha.danos.keySet());
		this.ficha.danos.forEach((id, n) -> {
			if (n >= AYUDA) {
				todos.add(id);
			}
		});
		return todos;
	}

	// --- Lo que no es un animal cualquiera -----------------------------------------------------------------------

	/** En Bedrock se ve la figura, que recibe los golpes por ella. */
	@Override
	public boolean broadcastToPlayer(ServerPlayer j) {
		return !Bedrock.es(j) && super.broadcastToPlayer(j);
	}

	@Override
	protected void updateInvisibilityStatus() {
		this.setInvisible(true);
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public void checkDespawn() {
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean canUsePortal(boolean porque) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean causeFallDamage(double alto, float cuanto, DamageSource por) {
		return false;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource por) {
		return switch (this.especie) {
			case ARANA -> SoundEvents.SPIDER_HURT;
			case JABALI -> SoundEvents.HOGLIN_HURT;
			case TORTUGA -> this.cubierta() ? SoundEvents.SHULKER_HURT_CLOSED : SoundEvents.TURTLE_HURT;
		};
	}

	@Override
	protected SoundEvent getDeathSound() {
		return switch (this.especie) {
			case ARANA -> SoundEvents.SPIDER_DEATH;
			case JABALI -> SoundEvents.HOGLIN_DEATH;
			case TORTUGA -> SoundEvents.RAVAGER_DEATH;
		};
	}

	@Override
	public float getVoicePitch() {
		return 0.55F + this.random.nextFloat() * 0.12F;
	}

	@Override
	protected float getSoundVolume() {
		return 1.6F;
	}

	private void suena(SoundEvent cual, float fuerza, float tono) {
		this.level().playSound(null, this.blockPosition(), cual, SoundSource.HOSTILE, fuerza, tono);
	}

	private boolean cubierta() {
		return this.hace == Hace.ESCONDE || this.hace == Hace.GIRA;
	}

	/** Solo le hacen daño los jugadores: ni caídas, ni lava, ni otras criaturas. */
	@Override
	public boolean hurtServer(ServerLevel nivel, DamageSource por, float cuanto) {
		if (por.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(nivel, por, cuanto);
		}
		if (!(por.getEntity() instanceof ServerPlayer j)) {
			return false;
		}
		if (this.cubierta()) {
			j.sendSystemMessage(Texto.de("&fEl caparazón la protege. Aléjate y espera a que salga"), true);
		}
		float antes = this.getHealth();
		boolean dado = super.hurtServer(nivel, por, cuanto * (this.cubierta() ? CUBIERTA : this.hace == Hace.MAREO ? ATURDIDA : 1));
		if (dado) {
			if (!j.isCreative()) {
				this.ficha.danos.merge(j.getUUID(), antes - this.getHealth(), Float::sum);
			}
			this.sola = 0;
			if (this.objetivo == null && vale(j)) {
				this.objetivo = j;
			}
			this.figura.encajar();
			nivel.sendParticles(this.hace == Hace.MAREO ? ParticleTypes.CRIT : ParticleTypes.DAMAGE_INDICATOR, this.getX(), this.getY() + this.getBbHeight() * 0.6, this.getZ(), 5, this.getBbWidth() * 0.35, 0.5, this.getBbWidth() * 0.35, 0.1);
		}
		return dado;
	}

	@Override
	protected boolean shouldDropLoot(ServerLevel nivel) {
		return false;
	}

	@Override
	protected int getBaseExperienceReward(ServerLevel nivel) {
		return 60;
	}

	@Override
	public void die(DamageSource por) {
		boolean ya = this.dead;
		super.die(por);
		if (!ya && this.dead) {
			this.figura.gesto(Gesto.MUERE);
			this.barra.removeAllPlayers();
			this.quitarCrias();
			if (por.getEntity() instanceof ServerPlayer j && !j.isCreative()) {
				this.ficha.danos.merge(j.getUUID(), AYUDA, Float::sum); // Lo que quita el último golpe se apunta después.
			}
			Caza.vencida(this, this.cazadores());
		}
	}

	@Override
	protected void tickDeath() {
		if (++this.deathTime < 50 || this.isRemoved() || !(this.level() instanceof ServerLevel nivel)) {
			return;
		}
		nivel.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.4, this.getZ(), 90, this.getBbWidth() * 0.5, 1, this.getBbWidth() * 0.5, 0.05);
		nivel.sendParticles(ParticleTypes.FIREWORK, this.getX(), this.getY() + 2, this.getZ(), 60, 1.2, 1, 1.2, 0.15);
		this.remove(RemovalReason.KILLED);
	}

	@Override
	public void onRemoval(RemovalReason por) {
		super.onRemoval(por);
		this.barra.removeAllPlayers();
		// Se quita al acabar el turno: aquí el juego puede estar recorriendo las entidades de la zona.
		var s = this.level().getServer();
		s.schedule(new net.minecraft.server.TickTask(s.getTickCount(), this.figura::quitar));
	}

	/** Se va sin que la hayan vencido. */
	void marcharse() {
		this.quitarCrias();
		if (this.level() instanceof ServerLevel nivel) {
			nivel.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.4, this.getZ(), 90, this.getBbWidth() * 0.5, 1, this.getBbWidth() * 0.5, 0.05);
		}
		this.discard();
	}

	private void quitarCrias() {
		this.level().getEntitiesOfClass(Spider.class, this.getBoundingBox().inflate(64), a -> a.entityTags().contains(CRIA)).forEach(Entity::discard);
	}

	// --- Qué hace ------------------------------------------------------------------------------------------------

	@Override
	public void tick() {
		super.tick();
		if (!this.isRemoved()) {
			this.figura.tick(this);
		}
	}

	static boolean vale(ServerPlayer j) {
		return j.isAlive() && !j.isCreative() && !j.isSpectator() && !j.isRemoved() && Sesion.iniciada(j) && !Juegos.juega(j);
	}

	private double lejosDeCasa(Entity e) {
		return Math.sqrt(e.distanceToSqr(this.guarida.getX() + 0.5, e.getY(), this.guarida.getZ() + 0.5));
	}

	/** De su costado al jugador, en horizontal. */
	private double hueco(Entity e) {
		return Math.hypot(e.getX() - this.getX(), e.getZ() - this.getZ()) - this.getBbWidth() / 2;
	}

	private void pasar(Hace h, Gesto g) {
		this.hace = h;
		this.desde = this.t;
		this.figura.gesto(g);
	}

	private void descansar(int tics) {
		this.pasar(Hace.SUELTA, Gesto.NADA);
		this.espera = this.enfadada() ? tics * 2 / 3 : tics;
	}

	/** Ya ha atacado: termina el gesto sin moverse del sitio y después descansa. @param tics lo que le queda al gesto @param descanso desde ahora */
	private void rematar(Gesto g, int tics, int descanso) {
		this.pasar(Hace.REMATA, g);
		this.remata = tics;
		this.despues = descanso - tics;
	}

	private boolean enfadada() {
		return this.getHealth() < this.getMaxHealth() / 2;
	}

	@Override
	protected void customServerAiStep(ServerLevel nivel) {
		super.customServerAiStep(nivel);
		this.t++;
		if (this.t % 10 == 0) {
			this.mirarAlrededor(nivel);
		}
		if (this.t % SEGUNDO == 0) {
			this.contar(nivel);
		}
		this.ondas.removeIf(o -> !this.avanza(nivel, o));
		int lleva = this.t - this.desde;
		switch (this.hace) {
			case SUELTA -> this.suelta(nivel);
			case MUERDE -> {
				this.quieta();
				if (lleva == 5) {
					this.alrededor(nivel, this.especie == Especie.JABALI ? MUERDE + 0.5 : 2.4, MORDISCO, 0.7, true);
				} else if (lleva > 11) {
					this.muerde = this.especie == Especie.TORTUGA ? 26 : 18;
					this.pasar(Hace.SUELTA, Gesto.NADA);
				}
			}
			case PREPARA -> this.prepara(nivel, lleva);
			case SALTO -> {
				if (lleva > 6 && (this.onGround() || this.isInWater()) || lleva > 60) {
					this.caer(nivel);
				}
			}
			case EMBISTE -> this.embiste(nivel, lleva);
			case GOLPEA -> {
				this.quieta();
				if (lleva > 14) {
					this.descansar(5 * SEGUNDO);
				}
			}
			case GIRA -> this.gira(nivel, lleva);
			case ESCONDE -> this.esconde(nivel, lleva);
			case MAREO -> {
				this.quieta();
				if (lleva % 8 == 0) {
					nivel.sendParticles(ParticleTypes.ENCHANTED_HIT, this.getX(), this.getY() + this.getBbHeight() + 0.4, this.getZ(), 10, 0.9, 0.2, 0.9, 0.05);
				}
				if (lleva > 3 * SEGUNDO) {
					this.descansar(3 * SEGUNDO);
				}
			}
			case RUGE -> {
				this.quieta();
				if (this.objetivo != null) {
					this.mirarA(this.objetivo.getX(), this.objetivo.getZ(), 8);
				}
				Rugido r = Rugido.de(this.especie);
				if (lleva == r.abre) {
					this.suena(r.suena, 2, 0.5F);
				} else if (lleva == r.cae) {
					nivel.sendParticles(this.suelo(nivel), this.getX(), this.getY() + 0.2, this.getZ(), 60, 1.6, 0.1, 1.6, 0.15);
					this.suena(SoundEvents.RAVAGER_STEP, 2, 0.6F);
					if (this.especie == Especie.ARANA && this.rugido && !this.crias) {
						this.crias = true;
						this.criar(nivel);
					}
				} else if (lleva >= r.acaba) {
					this.pasar(Hace.SUELTA, Gesto.NADA);
				}
			}
			case REMATA -> {
				this.quieta();
				if (lleva >= this.remata) {
					this.descansar(this.despues);
				}
			}
		}
		this.figura.mirar(this.hace == Hace.MAREO || this.hace == Hace.EMBISTE || this.hace == Hace.SALTO || this.cubierta() ? null : this.objetivo);
	}

	private void quieta() {
		this.getNavigation().stop();
		this.setDeltaMovement(this.getDeltaMovement().multiply(0.5, 1, 0.5));
	}

	private void mirarA(double x, double z, float maximo) {
		float va = (float) Math.toDegrees(Math.atan2(this.getX() - x, z - this.getZ()));
		float giro = Mth.approachDegrees(this.yBodyRot, va, maximo);
		this.setYRot(giro);
		this.yBodyRot = giro;
		this.setYHeadRot(giro);
	}

	/** Si lo tiene delante: para morder no se gira de golpe. */
	private boolean encara(Entity e) {
		return e.position().subtract(this.position()).multiply(1, 0, 1).normalize().dot(this.frente()) > 0.85;
	}

	private Vec3 frente() {
		double a = Math.toRadians(this.yBodyRot);
		return new Vec3(-Math.sin(a), 0, Math.cos(a));
	}

	/** Elige a quién atacar, enseña su barra y se presenta a quien la ve por primera vez. */
	private void mirarAlrededor(ServerLevel nivel) {
		for (ServerPlayer j : nivel.players()) {
			boolean cerca = j.distanceTo(this) < BARRA && !Juegos.juega(j) && this.isAlive();
			if (cerca && !this.barra.getPlayers().contains(j)) {
				this.barra.addPlayer(j);
			} else if (!cerca) {
				this.barra.removePlayer(j);
			}
			if (cerca && j.distanceTo(this) < VISTA && this.presentada.add(j.getUUID())) {
				Juegos.titulo(j, "&6&l" + this.especie.nombre, switch (this.especie) {
					case ARANA -> "&fApártate si levanta las patas";
					case JABALI -> "&fHaz que choque contra un árbol";
					case TORTUGA -> "&fSalta cuando golpee el suelo";
				}, 5, 60, 15);
				if (this.presentada.size() == 1) {
					this.ruge = true;
				} else {
					this.suena(this.getHurtSound(null), 2, 0.5F);
				}
			}
		}
		this.barra.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0, 1));
		if (this.objetivo != null && (!vale(this.objetivo) || this.objetivo.level() != nivel || this.objetivo.distanceTo(this) > VISTA + 12 || this.lejosDeCasa(this.objetivo) > CORREA)) {
			this.objetivo = null;
		}
		if (this.objetivo == null || this.t % 60 == 0) {
			nivel.players().stream().filter(j -> vale(j) && j.distanceTo(this) < VISTA && this.lejosDeCasa(j) < CORREA).min(Comparator.comparingDouble(j -> j.distanceToSqr(this))).ifPresent(j -> this.objetivo = j);
		}
	}

	/** Cuantos más la atacan, más aguanta. Si se queda sola, se recupera. */
	private void contar(ServerLevel nivel) {
		int n = Math.min(MUCHOS, (int) nivel.players().stream().filter(j -> vale(j) && j.distanceTo(this) < BARRA).count());
		if (n > this.vistos) {
			float parte = this.getHealth() / this.getMaxHealth();
			this.vistos = n;
			this.poner(Attributes.MAX_HEALTH, this.vida(n));
			this.setHealth(this.getMaxHealth() * parte);
		}
		this.sola = this.objetivo == null ? this.sola + 1 : 0;
		if (this.sola > 20 && this.getHealth() < this.getMaxHealth()) {
			this.heal(this.getMaxHealth() * 0.02F);
		}
		this.ficha.salud = this.getHealth() / this.getMaxHealth();
		if (this.isInWater() && this.t % (5 * SEGUNDO) == 0 || this.lejosDeCasa(this) > CORREA + 14 || this.getY() < this.guarida.getY() - 24) {
			this.volver(nivel);
		}
		this.alto = this.objetivo != null && (this.objetivo.getY() > this.getY() + 4.5 || this.getNavigation().isDone() && this.hueco(this.objetivo) > 4) ? this.alto + 1 : 0;
	}

	private void volver(ServerLevel nivel) {
		nivel.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.4, this.getZ(), 60, 1.2, 1, 1.2, 0.05);
		this.teleportTo(this.guarida.getX() + 0.5, this.guarida.getY(), this.guarida.getZ() + 0.5);
		this.setDeltaMovement(Vec3.ZERO);
		this.descansar(3 * SEGUNDO);
	}

	private void suelta(ServerLevel nivel) {
		if (this.especie == Especie.TORTUGA && this.escondidas < 2 && this.getHealth() < this.getMaxHealth() * (this.escondidas == 0 ? 0.66F : 0.33F)) {
			this.escondidas++;
			this.suena(SoundEvents.SHULKER_CLOSE, 2, 0.5F);
			this.pasar(Hace.ESCONDE, Gesto.ESCONDE);
			return;
		}
		if (!this.rugido && this.enfadada()) {
			this.rugido = this.ruge = true;
		}
		if (this.ruge) { // Al ver al primero que llega y cuando se enfada.
			this.ruge = false;
			this.pasar(Hace.RUGE, Gesto.RUGE);
			return;
		}
		ServerPlayer j = this.objetivo;
		if (j == null) {
			if (this.t % 90 == 0) {
				double a = this.random.nextDouble() * Math.PI * 2, r = this.random.nextDouble() * 9;
				this.getNavigation().moveTo(this.guarida.getX() + 0.5 + Math.cos(a) * r, this.guarida.getY(), this.guarida.getZ() + 0.5 + Math.sin(a) * r, 0.6);
			}
			return;
		}
		double d = this.hueco(j);
		if (this.especie == Especie.JABALI && d < JUNTO) {
			this.getNavigation().stop();
			this.mirarA(j.getX(), j.getZ(), 8);
		} else if (this.t % 8 == 0) {
			this.getNavigation().moveTo(j, 1);
		}
		this.getLookControl().setLookAt(j, 20, 20);
		this.muerde--;
		if (--this.espera <= 0 && d < 24) {
			this.turno++;
			this.seguidas = 0;
			this.avisa(j);
		} else if (this.muerde <= 0 && (this.especie == Especie.JABALI ? d < MUERDE && this.encara(j) : d < 1.7) && Math.abs(j.getY() - this.getY()) < 4) {
			this.mirarA(j.getX(), j.getZ(), 90);
			this.pasar(Hace.MUERDE, Gesto.ATACA);
			this.suena(this.especie == Especie.ARANA ? SoundEvents.SPIDER_AMBIENT : this.especie == Especie.JABALI ? SoundEvents.HOGLIN_ATTACK : SoundEvents.RAVAGER_ATTACK, 1.4F, 0.7F);
		}
	}

	private void avisa(ServerPlayer j) {
		this.blanco = j.position();
		this.tira = this.alto >= 6 || this.especie == Especie.ARANA && this.turno % 2 == 1;
		this.pasar(Hace.PREPARA, switch (this.especie) {
			case ARANA -> this.tira ? Gesto.TEJE : Gesto.PREPARA;
			case JABALI -> Gesto.PREPARA;
			case TORTUGA -> this.tira ? Gesto.LANZA : this.hueco(j) > 8 || this.turno % 3 == 0 ? Gesto.ESCONDE : Gesto.PISOTON;
		});
		this.suena(this.especie == Especie.ARANA ? SoundEvents.SPIDER_AMBIENT : this.especie == Especie.JABALI ? SoundEvents.HOGLIN_ANGRY : SoundEvents.RAVAGER_ROAR, 2, 0.6F);
	}

	// --- Los ataques ----------------------------------------------------------------------------------------------

	private int tarda() {
		return this.especie == Especie.ARANA ? 20 : this.especie == Especie.JABALI ? 25 : this.figura.gesto() == Gesto.ESCONDE ? 18 : 27;
	}

	/** El aviso de que algo va a caer ahí: diez chispas que giran con el tiempo. */
	static void circulo(ServerLevel nivel, Vec3 centro, double r, int t) {
		for (int i = 0; i < 10; i++) {
			double a = Math.PI * 2 * (i / 10.0 + t * 0.013);
			nivel.sendParticles(ParticleTypes.CRIT, centro.x + Math.cos(a) * r, centro.y + 0.15, centro.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
		}
	}

	private void prepara(ServerLevel nivel, int lleva) {
		this.quieta();
		int queda = this.tarda() - lleva;
		if (queda > 7 && this.objetivo != null) {
			this.blanco = this.objetivo.position();
		}
		this.mirarA(this.blanco.x, this.blanco.z, 14);
		if (this.tira || this.especie == Especie.ARANA) {
			circulo(nivel, this.blanco, this.tira ? 2.6 : 4, this.t);
		} else if (this.especie == Especie.JABALI && lleva % 5 == 0) {
			Vec3 f = this.frente();
			nivel.sendParticles(this.suelo(nivel), this.getX() + f.x * 1.2, this.getY() + 0.2, this.getZ() + f.z * 1.2, 14, 0.5, 0.1, 0.5, 0.15);
			this.suena(SoundEvents.HOE_TILL.value(), 1.2F, 0.6F);
		}
		if (queda > 0) {
			return;
		}
		if (this.tira) {
			this.lanzar(nivel);
			return;
		}
		this.tocados.clear();
		switch (this.especie) {
			case ARANA -> {
				Vec3 d = this.blanco.subtract(this.position());
				double tics = 20;
				this.setDeltaMovement(d.x * 0.09 / (1 - Math.pow(0.91, tics)), 0.9 + Math.clamp(d.y * 0.06, -0.2, 0.6), d.z * 0.09 / (1 - Math.pow(0.91, tics)));
				this.setOnGround(false);
				this.needsSync = true;
				this.suena(SoundEvents.RAVAGER_STEP, 2, 0.6F);
				this.pasar(Hace.SALTO, Gesto.SALTA);
			}
			case JABALI -> {
				this.rumbo = this.blanco.subtract(this.position()).multiply(1, 0, 1).normalize();
				this.pasar(Hace.EMBISTE, Gesto.EMBISTE);
			}
			case TORTUGA -> {
				if (this.figura.gesto() == Gesto.ESCONDE) {
					this.pasar(Hace.GIRA, Gesto.GIRA);
				} else {
					this.pisoton(nivel);
					this.pasar(Hace.GOLPEA, Gesto.PISOTON);
				}
			}
		}
	}

	private BlockParticleOption suelo(ServerLevel nivel) {
		BlockState b = nivel.getBlockState(this.blockPosition().below());
		return new BlockParticleOption(ParticleTypes.BLOCK, b.isAir() ? Blocks.DIRT.defaultBlockState() : b);
	}

	/** La araña, telaraña que deja sin correr; las otras, un pedrusco que tira de donde se esté subido. */
	private void lanzar(ServerLevel nivel) {
		boolean seda = this.especie == Especie.ARANA;
		List<Vec3> caen = new ArrayList<>(List.of(this.blanco));
		if (this.enfadada()) {
			nivel.players().stream().filter(j -> j != this.objetivo && vale(j) && j.distanceTo(this) < 24).limit(2).forEach(j -> caen.add(j.position()));
		}
		Vec3 boca = this.position().add(this.frente().scale(this.getBbWidth() * 0.6)).add(0, this.getBbHeight() * 0.5, 0);
		ParticleOptions que = seda ? ParticleTypes.ITEM_COBWEB : new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState());
		for (Vec3 c : caen) {
			Vec3 va = c.add(0, 0.6, 0).subtract(boca);
			int pasos = (int) (va.length() * 2);
			for (int i = 0; i < pasos; i++) {
				Vec3 p = boca.add(va.scale(i / (double) pasos)).add(0, Math.sin(Math.PI * i / pasos) * va.length() * 0.12, 0);
				nivel.sendParticles(que, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0);
			}
			nivel.sendParticles(que, c.x, c.y + 0.4, c.z, 70, 1.3, 0.4, 1.3, 0.05);
			nivel.playSound(null, BlockPos.containing(c), seda ? SoundEvents.COBWEB_PLACE : SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.8F, 0.6F);
			for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, new AABB(c, c).inflate(2.6, 2.4, 2.6), Presa::vale)) {
				if (seda) {
					this.herir(nivel, j, 4, Vec3.ZERO, 0);
					j.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 3 * SEGUNDO, 3, false, true));
				} else {
					this.herir(nivel, j, MORDISCO, j.position().subtract(this.position()).multiply(1, 0, 1).normalize().scale(0.9), 0.5);
				}
			}
		}
		this.alto = 0;
		this.suena(seda ? SoundEvents.SPIDER_HURT : SoundEvents.RAVAGER_ATTACK, 1.6F, 0.5F);
		if (this.especie == Especie.JABALI) {
			this.descansar(4 * SEGUNDO);
		} else {
			this.rematar(this.figura.gesto(), seda ? 14 : 11, 4 * SEGUNDO);
		}
	}

	private void caer(ServerLevel nivel) {
		nivel.sendParticles(this.suelo(nivel), this.getX(), this.getY() + 0.2, this.getZ(), 160, 2.6, 0.2, 2.6, 0.2);
		this.suena(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.6F, 0.8F);
		this.alrededor(nivel, 2.6, GOLPE, 1, false);
		this.rematar(Gesto.CAE, 14, 5 * SEGUNDO);
	}

	/** Cuánto le queda al hocico para chocar con algo que no puede subir de un paso. */
	private double libre(ServerLevel nivel) {
		double menos = VELOZ;
		for (int i = -1; i <= 1; i++) {
			Vec3 sale = this.position().add(-this.rumbo.z * FRENTE * i, this.maxUpStep() + 0.1, this.rumbo.x * FRENTE * i);
			BlockHitResult da = nivel.clip(new ClipContext(sale, sale.add(this.rumbo.scale(HOCICO + VELOZ)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
			if (da.getType() != HitResult.Type.MISS) {
				menos = Math.min(menos, da.getLocation().distanceTo(sale) - HOCICO);
			}
		}
		return Math.max(menos, 0);
	}

	private void chocar(ServerLevel nivel) {
		this.topa = 0;
		this.suena(SoundEvents.ANVIL_LAND, 0.8F, 0.6F);
		this.suena(SoundEvents.HOGLIN_HURT, 2, 0.5F);
		nivel.sendParticles(this.suelo(nivel), this.getX() + this.rumbo.x * HOCICO, this.getY() + 1.5, this.getZ() + this.rumbo.z * HOCICO, 60, 0.7, 0.8, 0.7, 0.2);
		this.pasar(Hace.MAREO, Gesto.MAREO);
	}

	private void embiste(ServerLevel nivel, int lleva) {
		if (this.topa > 0) {
			this.setDeltaMovement(0, this.getDeltaMovement().y, 0);
			if (--this.topa == 0) {
				this.chocar(nivel);
			}
			return;
		}
		double antes = this.getDeltaMovement().horizontalDistance(), va = this.libre(nivel);
		this.topa = va < VELOZ ? RETRASO : 0;
		this.setDeltaMovement(this.rumbo.x * va, this.getDeltaMovement().y, this.rumbo.z * va);
		this.mirarA(this.getX() + this.rumbo.x, this.getZ() + this.rumbo.z, 90);
		nivel.sendParticles(this.suelo(nivel), this.getX(), this.getY() + 0.2, this.getZ(), 5, 0.6, 0.1, 0.6, 0.1);
		if (lleva % 4 == 0) {
			this.suena(SoundEvents.RAVAGER_STEP, 1.4F, 0.9F);
		}
		for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().move(this.rumbo).inflate(0.4), Presa::vale)) {
			if (this.tocados.add(j.getUUID())) {
				this.herir(nivel, j, GOLPE + 1, this.rumbo.scale(1.3), 0.6);
			}
		}
		if (lleva > 3 && this.horizontalCollision && antes < 0.2) { // Con el costado.
			this.chocar(nivel);
		} else if (this.topa == 0 && (lleva > 34 || this.lejosDeCasa(this) > CORREA && this.rumbo.dot(Vec3.atCenterOf(this.guarida).subtract(this.position())) < 0)) {
			if (this.enfadada() && this.seguidas++ == 0 && this.objetivo != null) {
				this.avisa(this.objetivo);
			} else {
				this.descansar(5 * SEGUNDO);
			}
		}
	}

	private void pisoton(ServerLevel nivel) {
		this.ondas.add(new Onda(this.position()));
		nivel.sendParticles(this.suelo(nivel), this.getX(), this.getY() + 0.2, this.getZ(), 140, 2, 0.2, 2, 0.2);
		this.suena(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.6F);
	}

	/** @return si sigue */
	private boolean avanza(ServerLevel nivel, Onda o) {
		o.radio += 0.62;
		int puntos = (int) (o.radio * 5);
		for (int i = 0; i < puntos; i++) {
			double a = Math.PI * 2 * i / puntos, x = o.centro.x + Math.cos(a) * o.radio, z = o.centro.z + Math.sin(a) * o.radio;
			int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
			if (Math.abs(y - o.centro.y) < 4) {
				BlockState b = nivel.getBlockState(BlockPos.containing(x, y - 1, z));
				nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, b), x, y + 0.15, z, 2, 0.1, 0.1, 0.1, 0.1);
			}
		}
		for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, new AABB(o.centro, o.centro).inflate(o.radio + 1, 3, o.radio + 1), Presa::vale)) {
			if (j.onGround() && Math.abs(Math.hypot(j.getX() - o.centro.x, j.getZ() - o.centro.z) - o.radio) < 0.8) {
				this.herir(nivel, j, GOLPE, j.position().subtract(o.centro).multiply(1, 0, 1).normalize().scale(0.6), 0.55);
			}
		}
		return o.radio < 12;
	}

	/** Escondida en el caparazón, da vueltas como una peonza detrás de alguien. */
	private void gira(ServerLevel nivel, int lleva) {
		this.getNavigation().stop();
		if (this.objetivo != null) {
			Vec3 va = this.objetivo.position().subtract(this.position()).multiply(1, 0, 1);
			if (va.lengthSqr() > 1) {
				this.rumbo = this.rumbo.scale(0.9).add(va.normalize().scale(0.1)).normalize();
			}
		}
		this.setDeltaMovement(this.rumbo.x * 0.42, this.getDeltaMovement().y, this.rumbo.z * 0.42);
		float giro = Mth.wrapDegrees(this.yBodyRot + 34);
		this.setYRot(giro);
		this.yBodyRot = giro;
		this.setYHeadRot(giro);
		if (lleva % 6 == 0) {
			this.tocados.clear();
			this.suena(SoundEvents.GRINDSTONE_USE, 1, 0.6F);
			nivel.sendParticles(this.suelo(nivel), this.getX(), this.getY() + 0.2, this.getZ(), 24, 1.4, 0.1, 1.4, 0.2);
		}
		for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(0.3), Presa::vale)) {
			if (this.tocados.add(j.getUUID())) {
				this.herir(nivel, j, GOLPE - 1, j.position().subtract(this.position()).multiply(1, 0, 1).normalize().scale(1.2), 0.4);
			}
		}
		if (lleva > 75 || this.lejosDeCasa(this) > CORREA) {
			this.pasar(Hace.MAREO, Gesto.MAREO);
		}
	}

	private void esconde(ServerLevel nivel, int lleva) {
		this.quieta();
		if (lleva == METIDA) {
			this.figura.gesto(Gesto.ESCONDIDA);
		} else if (lleva > METIDA && (lleva - METIDA) % CADA == RETUMBA) {
			this.pisoton(nivel);
		}
		if (lleva > 7 * SEGUNDO) {
			this.suena(SoundEvents.SHULKER_OPEN, 2, 0.5F);
			this.rematar(Gesto.SALE, 15, 2 * SEGUNDO);
		}
	}

	private void criar(ServerLevel nivel) {
		int n = Math.min(6, 2 + this.vistos);
		for (int i = 0; i < n; i++) {
			Mob a = EntityTypes.SPIDER.create(nivel, EntitySpawnReason.EVENT);
			double g = Math.PI * 2 * i / n;
			a.snapTo(this.getX() + Math.cos(g) * 3, this.getY() + 0.5, this.getZ() + Math.sin(g) * 3, 0, 0);
			a.getAttribute(Attributes.SCALE).setBaseValue(0.75);
			a.getAttribute(Attributes.MAX_HEALTH).setBaseValue(12);
			a.setHealth(12);
			a.addTag(CRIA);
			a.setTarget(this.objetivo);
			Vida.pasajera(nivel, a);
			nivel.sendParticles(ParticleTypes.ITEM_COBWEB, a.getX(), a.getY() + 0.4, a.getZ(), 20, 0.4, 0.3, 0.4, 0.05);
		}
		this.suena(SoundEvents.SPIDER_DEATH, 2, 1.4F);
	}

	/** A quienes están a esa distancia de su costado. @param delante si solo a los que tiene enfrente */
	private void alrededor(ServerLevel nivel, double lejos, float cuanto, double empuja, boolean delante) {
		Vec3 f = this.frente();
		for (ServerPlayer j : nivel.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(lejos, 1.5, lejos), Presa::vale)) {
			Vec3 va = j.position().subtract(this.position()).multiply(1, 0, 1).normalize();
			if (this.hueco(j) <= lejos && (!delante || va.dot(f) > 0.2)) {
				this.herir(nivel, j, cuanto, va.scale(empuja), 0.35);
			}
		}
	}

	private void herir(ServerLevel nivel, ServerPlayer j, float cuanto, Vec3 empuja, double sube) {
		if (j.hurtServer(nivel, this.damageSources().mobAttack(this), cuanto)) {
			this.ficha.heridos.add(j.getUUID());
			if (empuja.lengthSqr() > 0) {
				j.setDeltaMovement(empuja.x, sube, empuja.z);
				j.syncVelocity = true;
			}
		}
	}
}
