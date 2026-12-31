package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Contrasenas;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** La contraseña de quien entra se comprueba sin detener el juego de los demás. */
@Pseudo
@Mixin(targets = "xyz.nikitacartes.easyauth.commands.LoginCommand", remap = false)
abstract class EntrarMixin {
	@WrapMethod(method = "login(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)I")
	private static int calvoscraft$enOtroHilo(CommandSourceStack quien, String clave, Operation<Integer> original) {
		return Contrasenas.entrar(quien.getPlayer(), clave, () -> original.call(quien, clave));
	}
}
