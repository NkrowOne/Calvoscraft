package gg.calvos.craft.mixin;

import com.mojang.brigadier.ParseResults;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Texto;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
abstract class CommandsMixin {
	@Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinHuidas(ParseResults<CommandSourceStack> orden, String texto, CallbackInfo ci) {
		if (orden.getContext().getSource().getEntity() instanceof ServerPlayer j && Combate.prohibido(j, texto)) {
			j.sendSystemMessage(Texto.aviso("&cEstás en combate. Da la cara o corre, pero sin comandos."));
			ci.cancel();
		}
	}
}
