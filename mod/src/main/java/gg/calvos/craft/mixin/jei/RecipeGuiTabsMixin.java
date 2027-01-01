package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.recipes.RecipeGuiTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Las pestañas empiezan donde las tarjetas y no en la esquina redondeada de la ventana. */
@Pseudo
@Mixin(value = RecipeGuiTabs.class, remap = false)
abstract class RecipeGuiTabsMixin {
	@ModifyVariable(method = "initLayout", at = @At("HEAD"), argsOnly = true)
	private ImmutableRect2i calvoscraft$meter(ImmutableRect2i ventana) {
		return Recetario.activo() ? ventana.cropLeft(Recetario.MARGEN - 2).cropRight(Recetario.MARGEN - 2) : ventana;
	}
}
