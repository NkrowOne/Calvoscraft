package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.TextosFijos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El minimapa de Xaero llama «overworld» al mundo superior en la lista de puntos de referencia. Es solo el texto: las carpetas no cambian. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.world.container.MinimapWorldContainer", remap = false)
abstract class XaeroDimensionMixin {
	@Inject(method = "getSubName", at = @At("RETURN"), cancellable = true, require = 0)
	private void calvoscraft$dimension(CallbackInfoReturnable<String> cir) {
		cir.setReturnValue(TextosFijos.dimension(cir.getReturnValue()));
	}
}
