package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mezz.jei.library.transfer.PlayerRecipeTransferHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Lo mismo que en {@link BasicRecipeTransferHandlerMixin}, para la cuadrícula de 2×2 del inventario. */
@Pseudo
@Mixin(value = PlayerRecipeTransferHandler.class, remap = false)
abstract class PlayerRecipeTransferHandlerMixin {
	@ModifyExpressionValue(method = {
		"transferRecipe(Lnet/minecraft/world/inventory/InventoryMenu;Lnet/minecraft/world/item/crafting/RecipeHolder;Lmezz/jei/api/gui/ingredient/IRecipeSlotsView;Lnet/minecraft/world/entity/player/Player;ZZ)Lmezz/jei/api/recipe/transfer/IRecipeTransferError;",
		"transferRecipe(Lmezz/jei/api/recipe/transfer/IRecipeTransferContext;Z)Lmezz/jei/api/recipe/transfer/IRecipeTransferError;"
	}, at = @At(value = "INVOKE", target = "Lmezz/jei/api/recipe/transfer/IRecipeTransferHandlerHelper;recipeTransferHasServerSupport()Z"))
	private boolean calvoscraft$sinServidor(boolean esta) {
		return true;
	}
}
