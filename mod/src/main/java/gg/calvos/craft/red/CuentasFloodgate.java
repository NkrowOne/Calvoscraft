package gg.calvos.craft.red;

import gg.calvos.craft.juego.Cuentas;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.InstanceHolder;
import org.geysermc.floodgate.api.player.FloodgatePlayer;
import org.geysermc.floodgate.util.LinkedPlayer;

/** Le dice a Floodgate con qué cuenta de Java entra cada una de Bedrock que esté unida. Solo se carga si está Floodgate. */
public final class CuentasFloodgate {
	private static final AttributeKey<FloodgatePlayer> JUGADOR = AttributeKey.valueOf("floodgate-player");

	private CuentasFloodgate() {
	}

	/** El propio Floodgate ha comprobado ya la cuenta de Xbox cuando pregunta. Lo hace desde otro hilo. */
	@SuppressWarnings("deprecation")
	public static void preparar() {
		InstanceHolder.getHandshakeHandlers().addHandshakeHandler(d -> {
			if (!d.isFloodgatePlayer() || d.getBedrockData() == null) {
				return;
			}
			var bedrock = FloodgateApi.getInstance().createJavaPlayerId(Long.parseLong(d.getBedrockData().getXuid()));
			Cuentas.Java java = Cuentas.de(bedrock);
			if (java != null) {
				d.setLinkedPlayer(LinkedPlayer.of(java.nombre(), java.id(), bedrock));
			}
		});
	}

	/** Si por esta conexión entra alguien de Bedrock con su cuenta de Java. */
	public static boolean unida(Channel canal) {
		FloodgatePlayer j = canal == null ? null : canal.attr(JUGADOR).get();
		return j != null && j.isLinked();
	}
}
