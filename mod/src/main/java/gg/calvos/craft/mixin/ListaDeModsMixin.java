package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Marco;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mod Menu pinta por su cuenta la fila elegida, en negro. */
@Pseudo
@Mixin(targets = "com.terraformersmc.modmenu.gui.widget.ModListWidget", remap = false)
abstract class ListaDeModsMixin {
	@Inject(method = "drawSelectionHighlight", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$elegida(GuiGraphicsExtractor g, int x, int y, int w, int h, int borde, int fondo, CallbackInfo ci) {
		if (Marco.elegida(g, x, y - 2, w, h + 4)) {
			ci.cancel();
		}
	}
}
