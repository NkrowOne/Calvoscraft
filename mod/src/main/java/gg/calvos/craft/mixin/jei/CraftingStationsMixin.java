package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.recipes.CraftingStations;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Los muebles en los que se hace una receta van al lado de la primera tarjeta, no al de la cabecera. */
@Pseudo
@Mixin(value = CraftingStations.class, remap = false)
abstract class CraftingStationsMixin {
	@ModifyVariable(method = "calculateLayout", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static ImmutableRect2i calvoscraft$bajar(ImmutableRect2i ventana) {
		return Recetario.activo() ? ventana.cropTop(Recetario.BAJO_CABECERA) : ventana;
	}
}
