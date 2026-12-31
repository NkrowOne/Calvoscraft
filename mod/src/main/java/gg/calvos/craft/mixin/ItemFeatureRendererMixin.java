package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Mallas;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las esculturas se copian ya calculadas, en vez de repasar sus caras una a una en cada fotograma (ver Mallas). */
@Mixin(ItemFeatureRenderer.class)
abstract class ItemFeatureRendererMixin extends RenderTypeFeatureRenderer<ItemFeatureRenderer.Submit> {
	@Inject(method = "prepareMainSubmit", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$malla(ItemFeatureRenderer.Submit s, CallbackInfo ci) {
		if (Mallas.poner(s, this::getVertexBuilder)) {
			ci.cancel();
		}
	}
}
