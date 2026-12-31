package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Sombreadores;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Con sombreadores, los letreros que flotan no dan sombra: son una lámina, y la suya les caía encima y parpadeaba al moverse. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinSombra(Entity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z, float parcial, CallbackInfoReturnable<Boolean> cir) {
		if (e instanceof Display.TextDisplay && Sombreadores.enSombras()) {
			cir.setReturnValue(false);
		}
	}
}
