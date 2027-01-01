package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.gui.recipes.CraftingStations;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Los muebles en los que se hace una receta van dentro de la ventana, en la franja de debajo de la cabecera, y no en una pestaña por fuera. */
@Pseudo
@Mixin(value = CraftingStations.class, remap = false)
abstract class CraftingStationsMixin {
	@Shadow @Final private List<IRecipeSlotDrawable> recipeSlots;

	@Inject(method = "draw", at = @At("HEAD"))
	private void calvoscraft$franja(GuiGraphicsExtractor g, int x, int y, CallbackInfoReturnable<Optional<IRecipeSlotDrawable>> cir) {
		if (Recetario.activo() && !this.recipeSlots.isEmpty()) {
			Recetario.muebles(g, this.recipeSlots);
		}
	}

	/** Lo que sobresale por la izquierda: nada. */
	@Inject(method = "getWidth", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dentro(CallbackInfoReturnable<Integer> cir) {
		if (Recetario.activo()) {
			cir.setReturnValue(0);
		}
	}

	@Inject(method = "isMouseOver", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$encima(double x, double y, CallbackInfoReturnable<Boolean> cir) {
		if (Recetario.activo()) {
			cir.setReturnValue(this.recipeSlots.stream().anyMatch(s -> s.isMouseOver(x, y)));
		}
	}
}
