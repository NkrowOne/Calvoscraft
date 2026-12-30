package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Con una lanza no se empuja ni se desmonta a nadie en la ciudad. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@Inject(method = "stabAttack", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinEmpujar(EquipmentSlot mano, Entity e, float dano, boolean hiere, boolean empuja, boolean desmonta, CallbackInfoReturnable<Boolean> cir) {
		Player yo = (Player) (Object) this;
		if (!yo.level().isClientSide() && !Proteccion.puedeEmpujar(yo, e)) {
			cir.setReturnValue(false);
		}
	}
}
