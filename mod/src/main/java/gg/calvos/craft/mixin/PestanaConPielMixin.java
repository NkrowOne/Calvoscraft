package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La pestaña elegida ya se distingue por su color: sin el fondo ni la raya de Minecraft encima. */
@Mixin(MenuTabBar.MenuTabButton.class)
abstract class PestanaConPielMixin {
	@Inject(method = "renderMenuBackground", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinFondo(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, CallbackInfo ci) {
		if (Piel.activa()) {
			ci.cancel();
		}
	}

	@Inject(method = "renderFocusUnderline", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinRaya(GuiGraphicsExtractor g, Font f, int color, CallbackInfo ci) {
		if (Piel.activa()) {
			ci.cancel();
		}
	}
}
