package medidor.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El ratón del ordenador queda libre: el juego no lo captura nunca. */
@Mixin(MouseHandler.class)
abstract class RatonMixin {
	@Inject(method = {"grabMouse", "onMove", "onScroll", "handleAccumulatedMovement"}, at = @At("HEAD"), cancellable = true)
	private void medidor$libre(CallbackInfo ci) {
		ci.cancel();
	}
}
