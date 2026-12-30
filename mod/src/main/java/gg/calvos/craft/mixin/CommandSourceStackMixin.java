package gg.calvos.craft.mixin;

import com.mojang.brigadier.Message;
import com.mojang.brigadier.exceptions.CommandExceptionType;
import gg.calvos.craft.juego.Escritura;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.execution.TraceCallbacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** En vez de «No se han encontrado jugadores», cómo ver quién está en línea. */
@Mixin(CommandSourceStack.class)
abstract class CommandSourceStackMixin {
	@Inject(method = "handleError(Lcom/mojang/brigadier/exceptions/CommandExceptionType;Lcom/mojang/brigadier/Message;ZLnet/minecraft/commands/execution/TraceCallbacks;)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinJugador(CommandExceptionType fallo, Message mensaje, boolean varios, TraceCallbacks traza, CallbackInfo ci) {
		if (!varios && traza == null && Escritura.sinJugador((CommandSourceStack) (Object) this, fallo)) {
			ci.cancel();
		}
	}
}
