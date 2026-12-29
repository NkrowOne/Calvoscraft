package gg.calvos.craft.mixin;

import com.mojang.brigadier.ParseResults;
import gg.calvos.craft.juego.Combate;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Sesion;
import gg.calvos.craft.juego.Texto;
import gg.calvos.craft.juego.Viajes;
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
	private void calvoscraft$viajes(ParseResults<CommandSourceStack> orden, String texto, CallbackInfo ci) {
		if (!(orden.getContext().getSource().getEntity() instanceof ServerPlayer j) || !Sesion.iniciada(j)) {
			return;
		}
		String raiz = (texto.startsWith("/") ? texto.substring(1) : texto).split(" ", 2)[0];
		raiz = raiz.substring(raiz.indexOf(':') + 1);
		if (Combate.prohibido(j, raiz)) {
			j.sendSystemMessage(Texto.aviso("&cEstás en combate: no puedes usar comandos."));
			ci.cancel();
		} else if ((raiz.equals("enderchest") || raiz.equals("ec")) && Obra.activa(j)) {
			Obra.impide(j);
			ci.cancel();
		} else if (Viajes.atender(j, raiz)) {
			ci.cancel();
		}
	}
}
