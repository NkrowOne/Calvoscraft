package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Cada muerte sustituye a la anterior en el mapa, en vez de dejar otra marca. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.DeathpointHandler", remap = false)
abstract class DeathpointHandlerMixin {
	@ModifyExpressionValue(
		method = "createDeathpoint(Lnet/minecraft/world/entity/player/Player;Lxaero/hud/minimap/world/MinimapWorld;Z)V",
		slice = @Slice(from = @At(value = "FIELD", target = "Lxaero/hud/minimap/common/config/option/MinimapProfiledConfigOptions;OLD_DEATHPOINTS:Lxaero/lib/common/config/option/BooleanConfigOption;")),
		at = @At(value = "INVOKE", target = "Ljava/lang/Boolean;booleanValue()Z", ordinal = 0), require = 0
	)
	private boolean calvoscraft$sinAnteriores(boolean conservar) {
		return false;
	}
}
