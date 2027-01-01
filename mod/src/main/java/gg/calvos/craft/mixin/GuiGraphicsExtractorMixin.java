package gg.calvos.craft.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import gg.calvos.craft.cliente.Contenedores;
import gg.calvos.craft.cliente.Marcador;
import gg.calvos.craft.cliente.Marco;
import gg.calvos.craft.cliente.Piel;
import gg.calvos.craft.cliente.Recipiente;
import gg.calvos.craft.cliente.Sociales;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pone los dibujos y la letra de {@link Contenedores} en las pantallas de Minecraft. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
	// Las ventanas que llevan nuestro marco (Recipiente): su fondo, sus rótulos y algunas piezas no se dibujan, porque ya están los nuestros.

	@Inject(method = "innerBlit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIFFFFI)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$tapar(RenderPipeline modo, Identifier cual, int x0, int x1, int y0, int y1, float u0, float u1, float v0, float v1, int color, CallbackInfo ci) {
		if (Recipiente.tapa(cual) || Marco.sobra(cual) || Marcador.alimento((GuiGraphicsExtractor) (Object) this, cual, x0, x1, y0, y1, u0, v0, color)) {
			ci.cancel();
		}
	}

	@Inject(method = "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$piezaPropia(RenderPipeline modo, Identifier cual, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (Recipiente.pieza((GuiGraphicsExtractor) (Object) this, cual, x, y, w, h) || Sociales.pieza((GuiGraphicsExtractor) (Object) this, cual, x, y, w, h) || Piel.pieza((GuiGraphicsExtractor) (Object) this, cual, x, y, w, h, color) || Marcador.pieza((GuiGraphicsExtractor) (Object) this, cual, x, y, w, h, color)) {
			ci.cancel();
		}
	}

	@Inject(method = "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIIII)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$partePropia(RenderPipeline modo, Identifier cual, int ancho, int alto, int u, int v, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (Recipiente.pieza((GuiGraphicsExtractor) (Object) this, cual, x, y, w, h) || Sociales.pieza((GuiGraphicsExtractor) (Object) this, cual, x, y, w, h) || Marcador.parte((GuiGraphicsExtractor) (Object) this, cual, x, y, w, h, color)) {
			ci.cancel();
		}
	}

	// Los carteles, la cantidad y el desgaste, con nuestra letra y nuestras formas (Piel).

	@Inject(method = "tooltip", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$cartel(Font letra, List<ClientTooltipComponent> lineas, int x, int y, ClientTooltipPositioner donde, Identifier estilo, boolean aparte, CallbackInfo ci) {
		if (Piel.cartel((GuiGraphicsExtractor) (Object) this, lineas, x, y, donde, estilo)) {
			ci.cancel();
		}
	}

	@Inject(method = "itemCount", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$cantidad(Font letra, ItemStack objeto, int x, int y, String otra, CallbackInfo ci) {
		if (Piel.cantidad((GuiGraphicsExtractor) (Object) this, objeto, x, y, otra)) {
			ci.cancel();
		}
	}

	@Inject(method = "itemBar", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$desgaste(ItemStack objeto, int x, int y, CallbackInfo ci) {
		if (Piel.desgaste((GuiGraphicsExtractor) (Object) this, objeto, x, y)) {
			ci.cancel();
		}
	}

	@Inject(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$callar(Font letra, Component texto, int x, int y, int color, boolean sombra, CallbackInfo ci) {
		if (Recipiente.calla(texto)) {
			ci.cancel();
		}
	}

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
