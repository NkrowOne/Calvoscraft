package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.cliente.PanelJade;
import gg.calvos.craft.cliente.Piel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Jade mide su etiqueta aquí, y no al dibujarla: con nuestra letra, para que los textos quepan. */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.WailaTickHandler", remap = false)
abstract class EtiquetaMedidaMixin {
	@WrapMethod(method = "tickClient", require = 0)
	private void calvoscraft$medir(Operation<Void> original) {
		boolean si = PanelJade.propia() && Piel.entra();
		try {
			original.call();
		} finally {
			Piel.sale(si);
		}
	}
}
