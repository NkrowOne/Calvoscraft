package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Nombres;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Los botones de Solstice en el chat (aceptar un viaje, leer el correo) ejecutan los comandos con el nombre que ve el jugador. */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.api.text.Components", remap = false)
abstract class SolsticeBotonesMixin {
	@ModifyVariable(
		method = {"button(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/network/chat/Component;", "buttonSuggest"},
		at = @At("HEAD"), argsOnly = true, ordinal = 2
	)
	private static String calvoscraft$nombre(String orden) {
		return Nombres.boton(orden);
	}
}
