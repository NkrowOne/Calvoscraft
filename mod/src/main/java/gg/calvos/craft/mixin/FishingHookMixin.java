package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Con la caña no se sacan los animales ni las cosas de la parcela de otro. */
@Mixin(FishingHook.class)
abstract class FishingHookMixin {
	@Inject(method = "pullEntity", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinPescarLoAjeno(Entity presa, CallbackInfo ci) {
		if (!Proteccion.puedeRomper((FishingHook) (Object) this, presa.level(), presa.blockPosition())) {
			ci.cancel();
		}
	}
}
