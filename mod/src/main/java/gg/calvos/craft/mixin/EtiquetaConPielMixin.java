package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.PanelJade;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import snownee.jade.impl.ui.StyledElement;

/** El fondo de la etiqueta de Jade, con el de nuestras tarjetas. Su letra, en {@link EtiquetaConLetraMixin} y {@link EtiquetaMedidaMixin}. */
@Pseudo
@Mixin(targets = "snownee.jade.api.ui.BoxStyle", remap = false)
abstract class EtiquetaConPielMixin {
	@Shadow
	public Identifier sprite;
	@Shadow
	public boolean tooltip;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$panel(GuiGraphicsExtractor g, StyledElement que, float x, float y, float w, float h, float opaco, CallbackInfo ci) {
		if (this.tooltip && PanelJade.panel(g, this.sprite, x, y, w, h, opaco)) {
			ci.cancel();
		}
	}
}
