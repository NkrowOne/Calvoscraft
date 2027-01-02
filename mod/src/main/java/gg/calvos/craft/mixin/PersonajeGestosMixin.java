package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.RuedaGestos;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** El cuadro negro en el que tu personaje ensaya un gesto. */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.gui.widgets.PlayerPreview", remap = false)
abstract class PersonajeGestosMixin {
	@WrapOperation(method = "extractPreview", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), require = 0)
	private void calvoscraft$escenario(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
		if (!RuedaGestos.hueco(g, x0, y0, x1, y1)) {
			original.call(g, x0, y0, x1, y1, color);
		}
	}
}
