package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.cliente.UltimaMuerte;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** En el mapa grande, ir con un amigo manda /ir, que le pide permiso: la orden de serie de Xaero es /tp, que aquí no pueden usar los jugadores. */
@Pseudo
@Mixin(targets = "xaero.map.world.MapWorld", remap = false)
abstract class XaeroViajeMixin {
	@ModifyReturnValue(method = "getEffectivePlayerTeleportCommandFormat", at = @At("RETURN"), require = 0)
	private String calvoscraft$ir(String orden) {
		return UltimaMuerte.enElServidor() && orden != null && orden.startsWith("/tp ") ? "/ir {name}" : orden;
	}
}
