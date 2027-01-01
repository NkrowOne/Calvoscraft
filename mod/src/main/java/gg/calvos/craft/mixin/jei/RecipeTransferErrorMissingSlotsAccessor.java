package gg.calvos.craft.mixin.jei;

import java.util.Collection;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.library.transfer.RecipeTransferErrorMissingSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Qué ingredientes faltan: JEI solo enseña cuántos son. */
@Pseudo
@Mixin(value = RecipeTransferErrorMissingSlots.class, remap = false)
public interface RecipeTransferErrorMissingSlotsAccessor {
	@Accessor("slots")
	Collection<IRecipeSlotView> calvoscraft$cuales();
}
