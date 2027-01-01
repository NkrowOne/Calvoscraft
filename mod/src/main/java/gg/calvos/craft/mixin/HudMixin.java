package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import gg.calvos.craft.cliente.Marcador;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Los textos y los efectos de la pantalla de juego (cliente/Marcador.java). Los corazones y las barras pasan por {@link GuiGraphicsExtractorMixin}. */
@Mixin(Hud.class)
abstract class HudMixin {
	@WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
	private boolean calvoscraft$nivel(GuiGraphicsExtractor g, Font letra, int nivel) {
		return !Marcador.nivel(g, nivel);
	}

	@WrapWithCondition(method = {"extractSelectedItemName", "extractOverlayMessage"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V"))
	private boolean calvoscraft$letrero(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, int ancho, int color) {
		return !Marcador.letrero(g, texto, x + ancho / 2F, y, color);
	}

	@WrapWithCondition(method = "extractEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private boolean calvoscraft$efecto(GuiGraphicsExtractor g, RenderPipeline modo, Identifier cual, int x, int y, int w, int h, @Local MobEffectInstance e) {
		return !Marcador.efecto(g, e, x, y);
	}

	@WrapOperation(method = "extractEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
	private void calvoscraft$dibujoDelEfecto(GuiGraphicsExtractor g, RenderPipeline modo, Identifier cual, int x, int y, int w, int h, int color, Operation<Void> suya, @Local MobEffectInstance e) {
		suya.call(g, modo, cual, x, y - Marcador.sube(e), w, h, color);
		Marcador.tiempo(g, e, x - 3, y - 3);
	}
}
