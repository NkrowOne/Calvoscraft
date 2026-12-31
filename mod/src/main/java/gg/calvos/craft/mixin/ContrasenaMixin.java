package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Contrasenas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Aprovecha la comprobación que {@link Contrasenas} ya ha hecho en otro hilo. */
@Pseudo
@Mixin(targets = "xyz.nikitacartes.easyauth.utils.AuthHelper", remap = false)
abstract class ContrasenaMixin {
	@WrapMethod(method = "verifyPassword([CLjava/lang/String;)Z")
	private static boolean calvoscraft$yaCalculada(char[] clave, String cifrada, Operation<Boolean> original) {
		Boolean sabida = Contrasenas.sabida(clave, cifrada);
		return sabida != null ? sabida : original.call(clave, cifrada);
	}
}
