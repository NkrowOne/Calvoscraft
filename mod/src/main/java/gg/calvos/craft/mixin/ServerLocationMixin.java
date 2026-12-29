package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Viajes;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Casas y peticiones de viaje (/home, /tpa) son de Solstice, pero siguen las reglas de nuestros viajes. */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.api.ServerLocation", remap = false)
abstract class ServerLocationMixin {
	@WrapMethod(method = "teleport(Lnet/minecraft/server/level/ServerPlayer;Z)V")
	private void calvoscraft$conEspera(ServerPlayer jugador, boolean recordar, Operation<Void> original) {
		Viajes.salir(jugador, () -> original.call(jugador, recordar));
	}
}
