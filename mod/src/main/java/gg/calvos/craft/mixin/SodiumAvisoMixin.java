package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El aviso de donar que Sodium abre a los tres días de instalarlo. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen", remap = false)
abstract class SodiumAvisoMixin {
	@Inject(method = "checkPromptTimers", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinAviso(CallbackInfo ci) {
		ci.cancel();
	}
}
