package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import gg.calvos.craft.cliente.MapaPropio;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Con nuestro panel sobre el mapa grande sobran la brújula de Xaero, que está en inglés, y sus datos sueltos: las coordenadas ya salen abajo. */
@Pseudo
@Mixin(targets = "xaero.map.gui.GuiMap", remap = false)
abstract class XaeroPantallaMixin {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"), require = 0)
	private void calvoscraft$sinBrujula(GuiGraphicsExtractor g, RenderPipeline como, Identifier cual, int x, int y, float u, float v, int w, int h, int ancho, int alto, Operation<Void> original) {
		if (!MapaPropio.puesto(this)) {
			original.call(g, como, cual, x, y, u, v, w, h, ancho, alto);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lxaero/map/graphics/MapRenderHelper;drawCenteredStringWithBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIFFFF)V"), require = 0)
	private void calvoscraft$sinDatos(GuiGraphicsExtractor g, Font letra, String texto, int x, int y, int color, float r, float v, float a, float opaco, Operation<Void> original) {
		if (!MapaPropio.puesto(this)) {
			original.call(g, letra, texto, x, y, color, r, v, a, opaco);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lxaero/map/graphics/MapRenderHelper;drawCenteredStringWithBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIFFFF)V"), require = 0)
	private void calvoscraft$sinAvisos(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, int color, float r, float v, float a, float opaco, Operation<Void> original) {
		if (!MapaPropio.puesto(this)) {
			original.call(g, letra, texto, x, y, color, r, v, a, opaco);
		}
	}

	@ModifyVariable(method = "renderMessageScreen(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/lang/String;Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private String calvoscraft$preparando(String texto) {
		return "Preparing World Map...".equals(texto) ? "Preparando el mapa…" : texto;
	}
}
