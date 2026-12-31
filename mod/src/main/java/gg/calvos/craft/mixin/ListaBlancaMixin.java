package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Solstice pregunta a LuckPerms, y detiene el servidor hasta que responde, si cada jugador que entra puede saltarse la
 * lista blanca, también cuando no la hay. Con el primero tardaba más de un segundo.
 */
@Mixin(value = DedicatedPlayerList.class, priority = 2000)
abstract class ListaBlancaMixin {
	@WrapMethod(method = "isWhiteListed")
	private boolean calvoscraft$soloSiSeUsa(NameAndId quien, Operation<Boolean> original) {
		return !((PlayerList) (Object) this).isUsingWhitelist() || original.call(quien);
	}
}
