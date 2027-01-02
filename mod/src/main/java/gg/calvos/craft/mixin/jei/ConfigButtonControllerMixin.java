package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.common.config.IClientToggleState;
import mezz.jei.gui.overlay.ConfigButtonController;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El botón que solo se ve con la lista de objetos oculta ({@link IngredientListOverlayLayoutMixin}): al pulsarlo, vuelve. */
@Pseudo
@Mixin(value = ConfigButtonController.class, remap = false)
abstract class ConfigButtonControllerMixin {
	@Shadow @Final private IClientToggleState toggleState;

	@Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$mostrar(IJeiUserInput clic, CallbackInfoReturnable<Boolean> cir) {
		if (Recetario.activo()) {
			if (!clic.isSimulate()) {
				this.toggleState.setOverlayEnabled(true);
			}
			cir.setReturnValue(true);
		}
	}
}
