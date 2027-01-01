package gg.calvos.craft.juego;

import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Un animal de una prueba de acción ({@link Lance}). Lo ve solo quien la está jugando, no hace daño ni lo recibe, y no se guarda con el mundo.
 * Tiene el aspecto de su especie, pero no sus costumbres: lo que hace lo decide la prueba.
 */
final class Bicho extends PathfinderMob {
	final String especie;
	private final UUID dueno;
	/** Si la prueba lo lleva de un sitio a otro, sin caminar ni chocar con nada. */
	boolean guiado;
	/** El tic en que desaparece, tras salir volando de un golpe; 0 mientras sigue en juego. */
	int fuera;
	/** Cuándo apareció y otros datos de cada prueba. */
	int desde, hasta;
	boolean trampa;
	Vec3 sale = Vec3.ZERO, va = Vec3.ZERO;

	Bicho(ServerLevel nivel, String especie, UUID dueno) {
		super(tipo(especie), nivel);
		this.especie = especie;
		this.dueno = dueno;
		this.addTag(Lance.ETIQUETA);
		this.setSilent(true);
		this.setPersistenceRequired();
		this.talla(1);
		this.setPathfindingMalus(PathType.WATER, -1); // Nunca por el canal ni por la fuente.
		if (this.getAttribute(Attributes.STEP_HEIGHT) != null) {
			this.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.1);
		}
		if (this.getAttribute(Attributes.FOLLOW_RANGE) != null) {
			this.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(40);
		}
	}

	@SuppressWarnings("unchecked")
	private static EntityType<? extends PathfinderMob> tipo(String especie) {
		return (EntityType<? extends PathfinderMob>) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(especie));
	}

	/** Si hay una especie con ese nombre que pueda participar en una prueba. */
	static boolean existe(String especie) {
		return BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace(especie)).isPresent();
	}

	Bicho talla(double cuanto) {
		this.getAttribute(Attributes.SCALE).setBaseValue(cuanto);
		return this;
	}

	Bicho rapidez(double cuanto) {
		this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(cuanto);
		return this;
	}

	/** Si va por el aire, en línea recta. */
	boolean vuela() {
		return this.especie.equals("bee") || this.especie.equals("parrot") || this.especie.equals("bat");
	}

	boolean de(ServerPlayer j) {
		return j.getUUID().equals(this.dueno);
	}

	/** El sonido de su especie, o el que se dé si no lo tiene. @param cual «ambient», «hurt»… */
	SoundEvent voz(String cual, SoundEvent si_no) {
		return BuiltInRegistries.SOUND_EVENT.getOptional(Identifier.withDefaultNamespace("entity." + this.especie + "." + cual)).orElse(si_no);
	}

	void mirarA(double x, double z) {
		float giro = (float) Math.toDegrees(Math.atan2(this.getX() - x, z - this.getZ()));
		this.setYRot(giro);
		this.yBodyRot = giro;
		this.setYHeadRot(giro);
	}

	/** Lo coloca la prueba. */
	void llevar(Vec3 p) {
		if (p.subtract(this.position()).horizontalDistanceSqr() > 0.0004) {
			this.mirarA(p.x, p.z);
		}
		this.setPos(p);
	}

	@Override
	public void tick() {
		if (this.guiado) {
			this.setOldPosAndRot();
			this.tickCount++;
			return;
		}
		super.tick();
	}

	@Override
	public boolean broadcastToPlayer(ServerPlayer j) {
		return this.de(j) && super.broadcastToPlayer(j);
	}

	@Override
	public boolean hurtServer(ServerLevel nivel, DamageSource por, float cuanto) {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public void checkDespawn() {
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
	protected void pushEntities() {
	}

	@Override
	public boolean causeFallDamage(double alto, float cuanto, DamageSource por) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}
}
