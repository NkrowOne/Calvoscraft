package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.CajaDelChat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La caja donde se escribe: redondeada, del ancho del chat y con su misma letra. Ver {@link CajaDelChat}. */
@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
	@Shadow protected EditBox input;

	@Redirect(method = "init", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;fontFilterFishy:Lnet/minecraft/client/gui/Font;"))
	private Font calvoscraft$letra(Minecraft juego) {
		return CajaDelChat.letra(juego.fontFilterFishy);
	}

	@Redirect(method = "init", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/ChatScreen;font:Lnet/minecraft/client/gui/Font;"))
	private Font calvoscraft$letraDeSugerencias(ChatScreen pantalla) {
		return CajaDelChat.letra(Minecraft.getInstance().fontFilterFishy);
	}

	@ModifyConstant(method = "init", constant = @Constant(intValue = -805306368))
	private int calvoscraft$sugerencias(int color) {
		return CajaDelChat.SUGERENCIAS;
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void calvoscraft$colocar(CallbackInfo ci) {
		CajaDelChat.colocar(this.input);
	}

	@Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
	private void calvoscraft$caja(GuiGraphicsExtractor g, int x, int y, int x2, int y2, int color) {
		CajaDelChat.escribir(g, this.input);
	}
}
