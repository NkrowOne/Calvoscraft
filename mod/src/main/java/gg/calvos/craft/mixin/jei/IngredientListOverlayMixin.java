package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.gui.overlay.IngredientListOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Al mostrar u ocultar la lista, sus partes se colocan otra vez: el botón para recuperarla solo ocupa sitio cuando está oculta ({@link IngredientListOverlayLayoutMixin}). */
@Pseudo
@Mixin(value = IngredientListOverlay.class, remap = false)
abstract class IngredientListOverlayMixin {
	@Shadow private boolean screenPropertiesDirty;
	@Unique private boolean calvoscraft$lista = true;

	@Inject(method = "updateScreenPropertiesIfDirty", at = @At("HEAD"))
	private void calvoscraft$cambio(CallbackInfo ci) {
		if (this.calvoscraft$lista != Recetario.conLista()) {
			this.calvoscraft$lista = !this.calvoscraft$lista;
			this.screenPropertiesDirty = true;
		}
	}
}
