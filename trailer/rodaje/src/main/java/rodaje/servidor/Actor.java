package rodaje.servidor;

import com.mojang.authlib.GameProfile;
import java.util.Set;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.phys.Vec3;

/** Un jugador sin persona detrás: anda, pelea y muere con las mismas reglas que los demás. */
public final class Actor extends ServerPlayer {
	private Vec3 empuje;
	Papel papel;

	private Actor(MinecraftServer s, ServerLevel n, GameProfile p, ClientInformation i) {
		super(s, n, p, i);
	}

	static Actor crear(MinecraftServer s, String nombre) {
		GameProfile perfil = new GameProfile(UUIDUtil.createOfflinePlayerUUID(nombre), nombre);
		ClientInformation i = new ClientInformation("es_es", 2, ChatVisiblity.HIDDEN, true, 0x7f, HumanoidArm.RIGHT, false, true, ParticleStatus.ALL);
		Actor a = new Actor(s, s.overworld(), perfil, i);
		s.getPlayerList().placeNewPlayer(new Cable(), a, new CommonListenerCookie(perfil, 0, i, false));
		return a;
	}

	void llevar(ServerLevel n, double x, double y, double z, float yaw, float pitch) {
		stopRiding();
		teleportTo(n, x, y, z, Set.<Relative>of(), yaw, pitch, true);
		setDeltaMovement(Vec3.ZERO);
		setYHeadRot(yaw);
		setYBodyRot(yaw);
	}

	/** Con «cadaver» en el plano, el caído se queda tendido: la nube de humo taparía la calva. */
	@Override
	protected void tickDeath() {
		if (Estudio.quedan() && deathTime >= 18) {
			return;
		}
		super.tickDeath();
	}

	private boolean esperaba;

	@Override
	public boolean isClientAuthoritative() {
		return false;
	}

	@Override
	public void tick() {
		if (tickCount % 10 == 0) {
			connection.resetPosition();
			level().getChunkSource().move(this);
		}
		if (empuje != null) {
			setDeltaMovement(empuje);
			empuje = null;
		}
		super.tick();
		boolean listo = papel == null || papel.rodando();
		if (!listo) { // Hasta la claqueta, quieto y a salvo aunque esté en el aire: cargar el terreno lleva segundos.
			setDeltaMovement(Vec3.ZERO);
			setNoGravity(true);
			setPermanentlyInvulnerable(true);
			clearFire();
			esperaba = true;
		} else if (esperaba) {
			setNoGravity(false);
			setPermanentlyInvulnerable(false);
			esperaba = false;
		}
		if (papel != null && listo) {
			papel.mover(this);
		}
		doTick();
	}

	@Override
	public void knockback(double f, double x, double z, DamageSource d, float dano, boolean b) {
		super.knockback(f, x, z, d, dano, b);
		empuje = getDeltaMovement(); // El juego le devolvería la velocidad de antes: en los de verdad, el empujón lo calcula su cliente.
	}

	void golpear(Entity e, boolean critico) {
		if (critico) {
			setSprinting(false);
			fallDistance = Math.max(fallDistance, 0.6);
			setOnGround(false);
		}
		attack(e);
		gesto(InteractionHand.MAIN_HAND);
		resetAttackStrengthTicker();
	}

	void gesto(InteractionHand m) {
		swing(m, getItemInHand(m).getAttackAnimation(), true);
	}

	void usar(InteractionHand m) {
		gameMode.useItem(this, level(), getItemInHand(m), m);
	}

	static double distancia(LivingEntity a, LivingEntity b) {
		return Math.max(0, a.position().distanceTo(b.position()) - 0.3);
	}
}
