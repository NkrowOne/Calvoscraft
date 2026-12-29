package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Jade escribe el nombre del mod («Minecraft», «universal_graves») bajo la descripción de cada objeto. No aporta nada a quien juega.
 * Se fuerza la opción en vez de cambiar su archivo para que llegue también a quien ya tenía el juego instalado.
 */
@Pseudo
@Mixin(targets = "snownee.jade.impl.config.WailaConfig$General", remap = false)
abstract class WailaConfigGeneralMixin {
	@Inject(method = "showItemModNameTooltip", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinNombreDelMod(CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(false);
	}
}
