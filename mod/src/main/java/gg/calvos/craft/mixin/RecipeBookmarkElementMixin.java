package gg.calvos.craft.mixin;

import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** En las recetas guardadas, JEI escribe «Receta por» y el mod sin consultar {@link ModIdHelperMixin}. Sin identificador, omite esa línea. */
@Pseudo
@Mixin(targets = "mezz.jei.gui.overlay.elements.RecipeBookmarkElement", remap = false)
abstract class RecipeBookmarkElementMixin {
	@Redirect(
		method = "getTooltip(Lmezz/jei/common/gui/JeiTooltip;Lmezz/jei/api/ingredients/IIngredientRenderer;Lmezz/jei/api/ingredients/IIngredientHelper;Z)V",
		at = @At(value = "INVOKE", target = "Lmezz/jei/api/recipe/category/IRecipeCategory;getIdentifier(Ljava/lang/Object;)Lnet/minecraft/resources/Identifier;"),
		require = 0)
	private Identifier calvoscraft$sinNombreDelMod(@Coerce Object categoria, Object receta) {
		return null;
	}
}
