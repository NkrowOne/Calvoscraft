package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.local.LocalChannel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Floodgate añade lo que reconoce a los jugadores de Bedrock cuando su conexión ya está abierta. Si el primer mensaje llegaba antes, el jugador
 * entraba como si fuera de Java, con la ventana de la contraseña, o no llegaba a entrar. Ahora no se lee nada hasta que está puesto.
 */
@Pseudo
@Mixin(targets = "org.geysermc.floodgate.mod.inject.ModInjector$1", remap = false)
abstract class FloodgateEsperaMixin {
	@WrapMethod(method = "channelRead")
	private void calvoscraft$espera(ChannelHandlerContext contexto, Object conexion, Operation<Void> original) {
		if (!(conexion instanceof LocalChannel c)) { // Solo las que abre Geyser: las de Java siguen como siempre.
			original.call(contexto, conexion);
			return;
		}
		c.config().setAutoRead(false);
		original.call(contexto, conexion);
		c.eventLoop().execute(() -> c.config().setAutoRead(true)); // Va en la misma cola que lo de Floodgate, detrás.
	}
}
