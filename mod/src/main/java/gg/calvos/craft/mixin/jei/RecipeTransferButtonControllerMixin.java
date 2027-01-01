package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.gui.recipes.RecipeTransferButtonController;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El consejo del botón que coloca los ingredientes, más corto y con lo que falta ({@link Recetario#consejo}). */
@Pseudo
@Mixin(value = RecipeTransferButtonController.class, remap = false)
abstract class RecipeTransferButtonControllerMixin {
	@Shadow @Final private IRecipeLayoutDrawable<?> recipeLayout;
	@Shadow @Final private boolean showButtonShortcuts;
	@Shadow private IRecipeTransferError recipeTransferError;

	@Inject(method = "getTooltips(Lmezz/jei/api/gui/builder/ITooltipBuilder;)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$consejo(ITooltipBuilder texto, CallbackInfo ci) {
		if (this.showButtonShortcuts && Recetario.activo()) {
			Recetario.consejo(this.recipeLayout, this.recipeTransferError, texto);
			ci.cancel();
		}
	}
}
