package rodaje.mixin;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.cliente.Director;

/** Los planos con "sinCarteles" no enseñan los textos que flotan en el mundo, y los personajes de "ocultos" no se dibujan. */
@Mixin(EntityRenderDispatcher.class)
abstract class CartelMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void rodaje$sinCarteles(Entity e, Frustum f, double x, double y, double z, float parcial, CallbackInfoReturnable<Boolean> cir) {
		if (e.getType() == EntityTypes.TEXT_DISPLAY && Director.sinCarteles() || e.getType() == EntityTypes.PLAYER && Director.oculto(e.getScoreboardName())) {
			cir.setReturnValue(false);
		}
	}
}
