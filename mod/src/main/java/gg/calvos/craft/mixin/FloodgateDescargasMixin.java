package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.channel.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Los gráficos se descargan por el mismo puerto que el juego. Si la petición llega antes de que Floodgate prepare la conexión, Polymer ya la ha convertido
 * en una descarga y Floodgate, al no encontrar la parte del juego, la cortaba: al jugador le salía que no se habían cargado los gráficos.
 * Por una descarga no entra nadie, así que Floodgate la deja como está.
 */
@Pseudo
@Mixin(targets = "org.geysermc.floodgate.mod.inject.ModInjector$1$1", remap = false)
abstract class FloodgateDescargasMixin {
	@WrapMethod(method = "initChannel")
	private void calvoscraft$soloElJuego(Channel conexion, Operation<Void> original) {
		if (conexion.pipeline().get("packet_handler") != null) {
			original.call(conexion);
		}
	}
}
