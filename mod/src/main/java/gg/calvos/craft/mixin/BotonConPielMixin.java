package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;

/** En los libros, los carteles y la cama, el texto no es nuestro, pero los botones sí (Piel). */
@Mixin(AbstractButton.class)
abstract class BotonConPielMixin {
	@WrapMethod(method = "extractWidgetRenderState")
	private void calvoscraft$dibujar(GuiGraphicsExtractor g, int raton, int altura, float a, Operation<Void> original) {
		boolean si = Piel.entraEnBoton();
		try {
			original.call(g, raton, altura, a);
		} finally {
			Piel.sale(si);
		}
	}
}
