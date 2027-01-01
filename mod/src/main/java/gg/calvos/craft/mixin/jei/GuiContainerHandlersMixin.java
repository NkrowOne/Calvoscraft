package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recipiente;
import java.util.stream.Stream;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.library.gui.GuiContainerHandlers;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = GuiContainerHandlers.class, remap = false)
abstract class GuiContainerHandlersMixin {
	/** Las zonas que abren las recetas están donde Minecraft pone sus flechas. Las ventanas que las llevan en otro sitio tienen un botón en la cabecera. */
	@Inject(method = "getGuiClickableArea", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$boton(AbstractContainerScreen<?> s, double x, double y, CallbackInfoReturnable<Stream<IGuiClickableArea>> ci) {
		if (Recipiente.conBoton(s)) {
			ci.setReturnValue(Stream.empty());
		}
	}

	/** En los hornos, la flecha va un poco más a la derecha. */
	@ModifyVariable(method = "getGuiClickableArea", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private double calvoscraft$flecha(double x, AbstractContainerScreen<?> s) {
		return x - Recipiente.correFlecha(s);
	}
}
