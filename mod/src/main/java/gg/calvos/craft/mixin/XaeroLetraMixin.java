package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import gg.calvos.craft.cliente.Marcador;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import xaero.hud.minimap.info.render.InfoDisplayRenderer;

/** Las coordenadas y los demás datos que van debajo del minimapa, con nuestra letra. */
@Pseudo
@Mixin(value = InfoDisplayRenderer.class, remap = false)
abstract class XaeroLetraMixin {
	@WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"), require = 0)
	private boolean calvoscraft$dato(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, int color, boolean sombra) {
		return !Marcador.dato(g, letra, texto, x, y, color);
	}
}
