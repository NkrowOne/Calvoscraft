package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.GuiaMapa;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El giro y el aumento del minimapa en cada fotograma, para poner en su sitio el icono de la indicación. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.element.render.over.MinimapElementOverMapRendererHandler", remap = false)
abstract class XaeroIndicacionMixin {
	@Inject(method = "prepareRender", at = @At("HEAD"), require = 0)
	private void calvoscraft$comoEsta(double seno, double coseno, double zoom, int anchoFuera, int altoFuera, int medioAncho, int medioAlto, boolean circulo, float escala, CallbackInfo ci) {
		GuiaMapa.mapa(seno, coseno, zoom, medioAncho, circulo);
	}
}
