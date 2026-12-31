package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Solista;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Con un instrumento de viento en la mano, el clic derecho es para soplar. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$toca(CallbackInfo ci) {
		if (Solista.usa()) {
			ci.cancel();
		}
	}
}
