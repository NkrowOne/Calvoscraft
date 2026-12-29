package rodaje.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.cliente.Director;

/** El tamaño de lo que se graba no depende de la ventana ni del monitor. */
@Mixin(Window.class)
abstract class VentanaMixin {
	@Inject(method = "getWidth", at = @At("HEAD"), cancellable = true)
	private void rodaje$ancho(CallbackInfoReturnable<Integer> cir) {
		if (Director.ancho > 0) {
			cir.setReturnValue(Director.ancho);
		}
	}

	@Inject(method = "getHeight", at = @At("HEAD"), cancellable = true)
	private void rodaje$alto(CallbackInfoReturnable<Integer> cir) {
		if (Director.alto > 0) {
			cir.setReturnValue(Director.alto);
		}
	}
}
