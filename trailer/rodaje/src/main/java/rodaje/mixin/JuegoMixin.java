package rodaje.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rodaje.cliente.Director;

@Mixin(Minecraft.class)
abstract class JuegoMixin {
	@Inject(method = "runTick", at = @At("HEAD"))
	private void rodaje$antes(boolean avanza, CallbackInfo ci) {
		Director.antes((Minecraft) (Object) this);
	}

	@Inject(method = "renderFrame", at = @At("HEAD"))
	private void rodaje$justoAntes(boolean avanza, CallbackInfo ci) {
		Director.justoAntes((Minecraft) (Object) this);
	}

	@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render()V", shift = At.Shift.AFTER))
	private void rodaje$despues(boolean avanza, CallbackInfo ci) {
		Director.despues((Minecraft) (Object) this);
	}

	@Inject(method = "pauseIfInactive", at = @At("HEAD"), cancellable = true)
	private void rodaje$sinPausa(CallbackInfo ci) {
		ci.cancel();
	}
}
