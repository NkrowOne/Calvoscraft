package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.RuedaGestos;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los recuadros negros con texto de Emotecraft. */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.screen.utils.WidgetOutliner", remap = false)
abstract class PanelGestosMixin {
	@Inject(method = "extractPanel", at = @At("HEAD"), cancellable = true, require = 0)
	private static void calvoscraft$panel(GuiGraphicsExtractor g, int x, int y, int w, int h, float opaco, CallbackInfo ci) {
		if (RuedaGestos.panel(g, x, y, w, h, opaco)) {
			ci.cancel();
		}
	}
}
