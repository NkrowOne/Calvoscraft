package gg.calvos.craft.mixin;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.cliente.CajaDelChat;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mientras se escribe un comando que no está en la lista, sin el «<--[HERE]» de Minecraft: el servidor puede entenderlo. */
@Mixin(CommandSuggestions.class)
abstract class ErroresDelChatMixin {
	@Inject(method = "getExceptionMessage", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$claro(CommandSyntaxException e, CallbackInfoReturnable<FormattedCharSequence> cir) {
		if (CajaDelChat.enCalvosCraft()) {
			cir.setReturnValue(CajaDelChat.FUERA_DE_LA_LISTA.getVisualOrderText());
		}
	}

	/** La ayuda dice «jugador mensaje», no «<jugador> [<mensaje>]»; «force» y «confirmar» los ponen los botones. */
	@ModifyArg(method = "fillNodeUsage", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/FormattedCharSequence;forward(Ljava/lang/String;Lnet/minecraft/network/chat/Style;)Lnet/minecraft/util/FormattedCharSequence;"), index = 0)
	private String calvoscraft$sinSignos(String ayuda) {
		return CajaDelChat.enCalvosCraft() ? ayuda.replaceAll("\\[?\\b(force|confirmar)\\b]?", "").replaceAll("[<>\\[\\]()]", "").replace("|", " o ").strip() : ayuda;
	}
}
