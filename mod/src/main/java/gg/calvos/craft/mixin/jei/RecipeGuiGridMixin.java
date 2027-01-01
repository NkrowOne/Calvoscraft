package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.common.util.ImmutableSize2i;
import mezz.jei.gui.recipes.RecipeGuiGrid;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las recetas, una debajo de otra con la misma separación: JEI las reparte por todo el alto y deja huecos entre ellas. */
@Pseudo
@Mixin(value = RecipeGuiGrid.class, remap = false)
abstract class RecipeGuiGridMixin {
	@Shadow @Final private int columns;

	@Inject(method = "calculate", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$calcular(ImmutableSize2i cabe, ImmutableSize2i receta, int maximo, CallbackInfoReturnable<RecipeGuiGrid> cir) {
		if (Recetario.activo()) {
			cir.setReturnValue(new RecipeGuiGrid(Recetario.filas(cabe.height(), receta.height()), Recetario.columnas(cabe.width(), receta.width(), maximo)));
		}
	}

	@Inject(method = "getRecipeArea", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sitio(int cual, ImmutableRect2i cabe, ImmutableSize2i receta, int ancho, CallbackInfoReturnable<ImmutableRect2i> cir) {
		if (Recetario.activo()) {
			cir.setReturnValue(Recetario.sitio(cual, this.columns, cabe, receta.height(), ancho));
		}
	}
}
