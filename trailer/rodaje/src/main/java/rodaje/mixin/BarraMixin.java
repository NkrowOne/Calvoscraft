package rodaje.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rodaje.cliente.Director;

/** La barra de la misión no se ve en los planos que piden una pantalla limpia. */
@Mixin(BossHealthOverlay.class)
abstract class BarraMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void rodaje$sinBarra(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (Director.sinAviso()) {
			ci.cancel();
		}
	}
}
