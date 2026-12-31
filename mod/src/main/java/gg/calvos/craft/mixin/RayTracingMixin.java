package gg.calvos.craft.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las esculturas de la ciudad y los juguetes son dibujos colgados de un papel: el panel de Jade decía «Papel» al apuntarles. */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.RayTracing", remap = false)
abstract class RayTracingMixin {
	@Inject(method = "canBeTarget", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinDibujos(Entity cual, Entity quien, CallbackInfoReturnable<Boolean> cir) {
		if (cual instanceof Display) {
			cir.setReturnValue(false);
		}
	}
}
