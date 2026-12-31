package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Fijas;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Avisa de que empieza otro fotograma (ver Fijas). */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void calvoscraft$fotograma(CallbackInfo ci) {
		Fijas.fotograma();
	}
}
