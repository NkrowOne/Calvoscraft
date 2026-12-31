package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.cliente.Puntos;
import gg.calvos.craft.cliente.UltimaMuerte;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** El teletransporte a un punto manda /tp, que en el servidor solo pueden usar los administradores: a los demás no se les ofrece. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.WaypointTeleport", remap = false)
abstract class XaeroTeletransporteMixin {
	@ModifyReturnValue(method = "canTeleport", at = @At("RETURN"), require = 0)
	private boolean calvoscraft$soloSiPuede(boolean puede) {
		return puede && (!UltimaMuerte.enElServidor() || Puntos.puedeTp());
	}
}
