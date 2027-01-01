package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.gui.overlay.ingredients.IngredientGridWithNavigationLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** El panel de la lista, con menos borde: con el de JEI se perdía una columna de objetos. */
@Pseudo
@Mixin(value = IngredientGridWithNavigationLayout.class, remap = false)
abstract class IngredientGridWithNavigationLayoutMixin {
	@ModifyArg(method = "getAvailableGridArea(Lmezz/jei/common/config/IIngredientGridConfig;Lmezz/jei/common/util/ImmutableRect2i;Z)Lmezz/jei/common/util/ImmutableRect2i;", at = @At(value = "INVOKE", target = "Lmezz/jei/common/util/ImmutableRect2i;insetBy(I)Lmezz/jei/common/util/ImmutableRect2i;", ordinal = 1))
	private static int calvoscraft$dentro(int borde) {
		return Recetario.activo() ? borde - Recetario.MENOS_BORDE : borde;
	}

	@ModifyArg(method = "fromGridArea(Lmezz/jei/common/config/IIngredientGridConfig;Lmezz/jei/common/util/ImmutableRect2i;ILmezz/jei/common/util/ImmutableRect2i;Lmezz/jei/common/util/ImmutableRect2i;ZLmezz/jei/common/util/ImmutableRect2i;Z)Lmezz/jei/gui/overlay/ingredients/IngredientGridWithNavigationLayout;", at = @At(value = "INVOKE", target = "Lmezz/jei/common/util/ImmutableRect2i;expandBy(I)Lmezz/jei/common/util/ImmutableRect2i;"))
	private static int calvoscraft$fuera(int borde) {
		return Recetario.activo() ? borde - Recetario.MENOS_BORDE : borde;
	}
}
