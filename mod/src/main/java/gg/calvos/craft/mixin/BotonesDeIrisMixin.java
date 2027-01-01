package gg.calvos.craft.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los botones y los recuadros de las pantallas de Iris, con los dibujos de los demás menús. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.gui.GuiUtil", remap = false)
abstract class BotonesDeIrisMixin {
	@Inject(method = "drawButton", at = @At("HEAD"), cancellable = true, require = 0)
	private static void calvoscraft$boton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean encima, boolean apagado, CallbackInfo ci) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace(apagado ? "widget/button_disabled" : encima ? "widget/button_highlighted" : "widget/button"), x, y, w, h);
		ci.cancel();
	}

	@Inject(method = "drawPanel", at = @At("HEAD"), cancellable = true, require = 0)
	private static void calvoscraft$recuadro(GuiGraphicsExtractor g, int x, int y, int w, int h, CallbackInfo ci) {
		// El dibujo de las explicaciones lleva ocho puntos de aire alrededor.
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("tooltip/background"), x - 8, y - 8, w + 16, h + 16);
		ci.cancel();
	}
}
