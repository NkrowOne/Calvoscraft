package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import gg.calvos.craft.Bedrock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * EasyAuth deja entrar sin contraseña a quien viene de Bedrock, y para saberlo pregunta a Floodgate por su identificador. Con las cuentas
 * unidas, ese identificador es también el de la cuenta de Java: se mira la conexión, para que nadie más entre sin contraseña con ese nombre.
 */
@Pseudo
@Mixin(targets = "xyz.nikitacartes.easyauth.integrations.FloodgateApiHelper", remap = false)
abstract class FloodgateApiHelperMixin {
	@WrapMethod(method = "isFloodgatePlayer(Lnet/minecraft/world/entity/player/Player;)Z")
	private static boolean calvoscraft$porSuConexion(Player j, Operation<Boolean> original) {
		return j instanceof ServerPlayer s && Bedrock.es(s);
	}
}
