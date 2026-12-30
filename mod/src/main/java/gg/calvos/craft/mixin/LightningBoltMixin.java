package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los rayos no prenden nada en la ciudad ni en las bases protegidas. */
@Mixin(LightningBolt.class)
abstract class LightningBoltMixin {
	@Inject(method = "spawnFire", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinFuego(int intentos, CallbackInfo ci) {
		if (Proteccion.guardada((Entity) (Object) this)) {
			ci.cancel();
		}
	}
}
