package gg.calvos.craft.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El botón de Iris para ver el mundo sin las opciones delante, con el dibujo de los demás botones. De su imagen se toma el icono, sin el marco. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.gui.OldImageButton", remap = false)
abstract class IconosDeIrisMixin {
	private static final int MARCO = 2;

	@Inject(method = "renderTexture", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$boton(GuiGraphicsExtractor g, Identifier imagen, int x, int y, int u, int v, int salto, int w, int h, int ancho, int alto, CallbackInfo ci) {
		boolean encima = ((AbstractWidget) (Object) this).isHoveredOrFocused();
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace(encima ? "widget/button_highlighted" : "widget/button"), x, y, w, h);
		g.blit(RenderPipelines.GUI_TEXTURED, imagen, x + MARCO, y + MARCO, u + MARCO, v + MARCO, w - 2 * MARCO, h - 2 * MARCO, ancho, alto);
		ci.cancel();
	}
}
