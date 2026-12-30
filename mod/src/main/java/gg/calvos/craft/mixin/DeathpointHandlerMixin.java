package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.UltimaMuerte;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** En el servidor, morir no deja marca en el mapa: de encontrar la tumba se encarga su brújula. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.DeathpointHandler", remap = false)
abstract class DeathpointHandlerMixin {
	@Inject(method = "createDeathpoint(Lnet/minecraft/world/entity/player/Player;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinMarca(Player jugador, CallbackInfo ci) {
		if (UltimaMuerte.enElServidor()) {
			ci.cancel();
		}
	}
}
