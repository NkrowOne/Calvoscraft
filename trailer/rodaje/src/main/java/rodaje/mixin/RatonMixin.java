package rodaje.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El ratón del ordenador se queda libre: el juego cree que lo tiene, pero no lo toca. */
@Mixin(MouseHandler.class)
abstract class RatonMixin {
	@Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
	private void rodaje$libre(CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "isMouseGrabbed", at = @At("HEAD"), cancellable = true)
	private void rodaje$como(CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(true);
	}

	@Inject(method = {"onMove", "onScroll", "handleAccumulatedMovement"}, at = @At("HEAD"), cancellable = true)
	private void rodaje$quieto(CallbackInfo ci) {
		ci.cancel();
	}
}
