package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.BotonesDibujados;
import gg.calvos.craft.cliente.NocheTumba;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** En los menús dibujados, el botón se ilumina entero en vez de llevar el recuadro blanco de un hueco del inventario. */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
	@Shadow
	protected Slot hoveredSlot;

	@Inject(method = "extractSlotHighlightBack", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$detras(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (BotonesDibujados.sinRecuadro((AbstractContainerScreen<?>) (Object) this, this.hoveredSlot)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSlotHighlightFront", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$delante(GuiGraphicsExtractor g, CallbackInfo ci) {
		AbstractContainerScreen<?> yo = (AbstractContainerScreen<?>) (Object) this;
		NocheTumba.pintar(yo, g);
		BotonesDibujados.pintar(yo, this.hoveredSlot, g);
		if (BotonesDibujados.sinRecuadro(yo, this.hoveredSlot)) {
			ci.cancel();
		}
	}
}
