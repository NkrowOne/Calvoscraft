package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * JEI escribe también el nombre del mod en su lista, en las recetas y en sus pestañas. Es solo un rótulo: la búsqueda por mod («@minecraft»)
 * usa otro método y sigue funcionando.
 */
@Pseudo
@Mixin(targets = "mezz.jei.library.helpers.ModIdHelper", remap = false)
abstract class ModIdHelperMixin {
	@Inject(method = "isDisplayingModNameEnabled", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinNombreDelMod(CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(false);
	}
}
