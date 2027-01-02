package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import gg.calvos.craft.cliente.AvisoDeAbajo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Los mensajes de encima de la barra de objetos (cliente/AvisoDeAbajo.java). El nombre del objeto que se coge y la barra siguen como en Minecraft. */
@Mixin(value = Hud.class, priority = 900)
abstract class AvisoDeAbajoMixin {
	@WrapWithCondition(method = "extractOverlayMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V"))
	private boolean calvoscraft$aviso(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, int ancho, int color) {
		AvisoDeAbajo.dibujar(g, letra, texto, x + ancho / 2F, y, color);
		return false;
	}
}
