package gg.calvos.craft.juego;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** La de la contrarreloj del río ({@link Contrarreloj}): solo para quien corre, no se rompe, no empuja a nadie, pasa por encima de los nenúfares sin arrancarlos y no se guarda. */
public final class BarcaDeCarrera extends Boat {
	private final ServerPlayer quien;

	BarcaDeCarrera(ServerLevel nivel, ServerPlayer quien) {
		super(EntityTypes.MANGROVE_BOAT, nivel, () -> Items.AIR);
		this.quien = quien;
	}

	@Override
	protected boolean canAddPassenger(Entity e) {
		return e == this.quien && this.getPassengers().isEmpty();
	}

	@Override
	public InteractionResult interact(Player j, InteractionHand mano, Vec3 donde) {
		return InteractionResult.FAIL;
	}

	@Override
	public boolean hurtServer(ServerLevel nivel, DamageSource fuente, float dano) {
		return false;
	}

	@Override
	public boolean canCollideWith(Entity otra) {
		return false;
	}

	@Override
	public boolean canBeCollidedWith(Entity otra) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public void push(Entity otra) {
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity quien) {
		return this.position();
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
