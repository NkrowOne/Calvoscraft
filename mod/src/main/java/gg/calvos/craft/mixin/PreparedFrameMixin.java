package gg.calvos.craft.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import gg.calvos.craft.cliente.Directas;
import gg.calvos.craft.cliente.Fijas;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las esculturas que van directas a la gráfica se dibujan con lo demás que es macizo (ver Directas). */
@Mixin(FeatureRenderDispatcher.PreparedFrame.class)
abstract class PreparedFrameMixin {
	@Unique
	private Fijas.Grupo calvoscraft$directas;

	@Inject(method = "begin", at = @At("TAIL"))
	private void calvoscraft$recoger(FeatureFrameContext c, SubmitNodeStorage encargos, CallbackInfoReturnable<?> cir) {
		this.calvoscraft$directas = Directas.recoger(encargos);
	}

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void calvoscraft$dibujar(RenderPass pasada, CallbackInfo ci) {
		if (this.calvoscraft$directas != null) {
			this.calvoscraft$directas.dibujar(pasada);
		}
	}

	@Inject(method = "isEmpty", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$vacio(CallbackInfoReturnable<Boolean> cir) {
		if (this.calvoscraft$directas != null) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "close", at = @At("TAIL"))
	private void calvoscraft$fin(CallbackInfo ci) {
		this.calvoscraft$directas = null;
	}
}
