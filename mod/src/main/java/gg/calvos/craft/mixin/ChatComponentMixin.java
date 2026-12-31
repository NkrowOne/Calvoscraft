package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.ChatPropio;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cambia el dibujo del chat por el de {@link ChatPropio}. El historial, el desplazamiento y los clics siguen siendo los del juego. */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
	@Shadow @Final private static Component RESTRICTED_CHAT_MESSAGE_WITH_HOVER;
	@Shadow @Final private static Style QUEUE_EXPAND_TEXT_STYLE;
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private List<GuiMessage.Line> trimmedMessages;
	@Shadow private int chatScrollbarPos;

	@Shadow protected abstract int getHeight();

	@Shadow public abstract void addClientSystemMessage(Component mensaje);

	/** El chat de voz avisa desde su propio hilo si no hay micrófono, y ahí no se pueden preparar las letras: el aviso se perdía y podía coincidir con el dibujo del chat. */
	@Inject(method = "addClientSystemMessage", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$enSuHilo(Component mensaje, CallbackInfo ci) {
		if (!this.minecraft.isSameThread()) {
			this.minecraft.execute(() -> this.addClientSystemMessage(mensaje));
			ci.cancel();
		}
	}

	@ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true)
	private Component calvoscraft$propio(Component mensaje) {
		return ChatPropio.propio(mensaje);
	}

	@Inject(method = "addMessage", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sobra(Component mensaje, MessageSignature firma, GuiMessageSource origen, GuiMessageTag marca, CallbackInfo ci) {
		if (ChatPropio.sobra(mensaje)) {
			ci.cancel();
		}
	}

	@Redirect(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
	private List<FormattedCharSequence> calvoscraft$filas(GuiMessage mensaje, Font letra, int ancho) {
		return ChatPropio.filas(mensaje, this.trimmedMessages.isEmpty() ? null : this.trimmedMessages.getFirst().parent(), letra, ancho);
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dibuja(GuiGraphicsExtractor g, Font letra, int tic, int ratonX, int ratonY, ChatComponent.DisplayMode modo, boolean insertar, CallbackInfo ci) {
		this.calvoscraft$mensajes(g.textRenderer(modo.foreground ? GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR : GuiGraphicsExtractor.HoveredTextEffects.NONE, null), g, g.guiHeight(), tic, modo);
		ci.cancel();
	}

	@Inject(method = "captureClickableText", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$clic(ActiveTextCollector texto, int pantalla, int tic, ChatComponent.DisplayMode modo, CallbackInfo ci) {
		this.calvoscraft$mensajes(texto, null, pantalla, tic, modo);
		ci.cancel();
	}

	@Unique
	private void calvoscraft$mensajes(ActiveTextCollector texto, GuiGraphicsExtractor g, int pantalla, int tic, ChatComponent.DisplayMode modo) {
		long espera = this.minecraft.gui.chatListener().queueSize();
		ChatPropio.dibuja(texto, g, this.trimmedMessages, this.chatScrollbarPos, this.getHeight(), pantalla, tic, modo.foreground,
			modo.showRestrictedPrompt ? RESTRICTED_CHAT_MESSAGE_WITH_HOVER : null,
			espera > 0 ? Component.translatable("chat.queue", espera).setStyle(QUEUE_EXPAND_TEXT_STYLE) : null);
	}

	@Inject(method = "getLinesPerPage", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$porPagina(CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(ChatPropio.porPagina(this.getHeight()));
	}
}
