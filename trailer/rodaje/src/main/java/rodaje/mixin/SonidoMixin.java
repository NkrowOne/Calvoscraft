package rodaje.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.cliente.Sonidos;

@Mixin(SoundEngine.class)
abstract class SonidoMixin {
	@Shadow @Final private SoundManager soundManager;

	@Inject(method = "play", at = @At("HEAD"))
	private void rodaje$apuntar(SoundInstance s, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		Sonidos.apuntar(s, soundManager);
	}
}
