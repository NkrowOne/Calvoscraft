package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Contenedores;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Pone los dibujos y la letra de {@link Contenedores} en las pantallas de Minecraft. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
	@ModifyVariable(method = "innerBlit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIFFFFI)V", at = @At("HEAD"), argsOnly = true)
	private Identifier calvoscraft$dibujo(Identifier cual) {
		return Contenedores.dibujo(cual);
	}

	@ModifyVariable(
		method = {
			"blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
			"blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIIII)V"
		},
		at = @At("HEAD"), argsOnly = true
	)
	private Identifier calvoscraft$pieza(Identifier cual) {
		return Contenedores.pieza(cual);
	}

	@ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", at = @At("HEAD"), argsOnly = true)
	private Component calvoscraft$rotulo(Component texto, Font letra, Component mismo, int x, int y, int color, boolean sombra) {
		return Contenedores.rotulo(texto, color);
	}

	@ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;getVisualOrderText()Lnet/minecraft/util/FormattedCharSequence;"), argsOnly = true, ordinal = 2)
	private int calvoscraft$color(int color) {
		return Contenedores.color(color);
	}

	@ModifyVariable(method = "textWithWordWrap(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/FormattedText;IIIIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 3)
	private int calvoscraft$runas(int color) {
		return Contenedores.runas(color);
	}
}
