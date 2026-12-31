package medidor.mixin;

import medidor.Medidor;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class FotogramaMixin {
	@Inject(method = "runTick", at = @At("HEAD"))
	private void medidor$fotograma(boolean b, CallbackInfo ci) {
		Medidor.fotograma();
	}
}
