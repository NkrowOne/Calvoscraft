package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.cliente.UltimaMuerte;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** En el servidor no se teletransporta nadie desde el mapa, tampoco los administradores. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.WaypointTeleport", remap = false)
abstract class XaeroTeletransporteMixin {
	@ModifyReturnValue(method = "canTeleport", at = @At("RETURN"), require = 0)
	private boolean calvoscraft$nunca(boolean puede) {
		return puede && !UltimaMuerte.enElServidor();
	}
}
