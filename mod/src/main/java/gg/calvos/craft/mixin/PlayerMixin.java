package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Juegos;
import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Con una lanza no se empuja ni se desmonta a nadie en la ciudad, y quien mira una partida no interviene. */
@Mixin(Player.class)
abstract class PlayerMixin {
	/** Quien mira una partida no recoge nada, ni las flechas, y ninguna criatura lo persigue. */
	@Inject(method = "touch", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinRecoger(Entity e, CallbackInfo ci) {
		if (Juegos.mira((Entity) (Object) this)) {
			ci.cancel();
		}
	}

	@ModifyReturnValue(method = "canBeSeenAsEnemy", at = @At("RETURN"))
	private boolean calvoscraft$sinPerseguir(boolean si) {
		return si && !Juegos.mira((Entity) (Object) this);
	}

	@Inject(method = "stabAttack", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinEmpujar(EquipmentSlot mano, Entity e, float dano, boolean hiere, boolean empuja, boolean desmonta, CallbackInfoReturnable<Boolean> cir) {
		Player yo = (Player) (Object) this;
		if (!yo.level().isClientSide() && !Proteccion.puedeEmpujar(yo, e)) {
			cir.setReturnValue(false);
		}
	}
}
