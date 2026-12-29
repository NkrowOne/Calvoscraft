package rodaje.mixin;

import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.cliente.Director;

@Mixin(DeltaTracker.Timer.class)
abstract class RelojMixin {
	@Shadow private float deltaTicks;
	@Shadow private float deltaTickResidual;
	@Shadow private float realtimeDeltaTicks;
	@Shadow private long lastMs;
	@Shadow private long lastUiMs;

	@Inject(method = "advanceGameTime", at = @At("HEAD"), cancellable = true)
	private void rodaje$ticks(long ms, CallbackInfoReturnable<Integer> cir) {
		if (Director.parado()) {
			deltaTicks = Director.paso;
			deltaTickResidual = Director.parcial;
			lastMs = ms;
			cir.setReturnValue(Director.ticks);
		}
	}

	@Inject(method = "advanceRealTime", at = @At("HEAD"), cancellable = true)
	private void rodaje$real(long ms, CallbackInfo ci) {
		if (Director.parado()) {
			realtimeDeltaTicks = Director.paso;
			lastUiMs = ms;
			ci.cancel();
		}
	}
}
