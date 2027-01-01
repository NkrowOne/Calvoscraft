package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import java.util.List;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.elements.IconButton;
import mezz.jei.gui.recipes.RecipeOptionButtons;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los dos botones que ordenan las recetas no salen cuando solo hay una. */
@Pseudo
@Mixin(value = RecipeOptionButtons.class, remap = false)
abstract class RecipeOptionButtonsMixin {
	@Shadow @Final private List<IconButton> buttons;
	@Shadow private ImmutableRect2i area;

	@ModifyVariable(method = "updateLayout", at = @At("HEAD"), argsOnly = true)
	private ImmutableRect2i calvoscraft$subir(ImmutableRect2i ventana) {
		return Recetario.activo() ? ventana.cropBottom(10) : ventana;
	}

	@Inject(method = "updateLayout", at = @At("TAIL"))
	private void calvoscraft$quitar(ImmutableRect2i ventana, CallbackInfo ci) {
		if (Recetario.sinOrden()) {
			this.area = ImmutableRect2i.EMPTY;
			this.buttons.forEach(b -> b.updateBounds(ImmutableRect2i.EMPTY));
		}
	}
}
