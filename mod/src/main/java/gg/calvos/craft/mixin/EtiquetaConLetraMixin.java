package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.cliente.PanelJade;
import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Los textos de la etiqueta de Jade, con nuestra letra. */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.OverlayRenderer", remap = false)
abstract class EtiquetaConLetraMixin {
	@WrapMethod(method = "renderOverlay478757", require = 0)
	private static void calvoscraft$dibujar(GuiGraphicsExtractor g, float parte, Operation<Void> original) {
		boolean si = PanelJade.propia() && Piel.entra();
		try {
			original.call(g, parte);
		} finally {
			Piel.sale(si);
		}
	}
}
