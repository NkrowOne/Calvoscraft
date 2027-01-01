package gg.calvos.craft.cliente;

import de.maxhenkel.voicechat.VoicechatClient;
import gg.calvos.craft.CalvosCraft;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

/** Las caras de quienes están en tu llamada. Simple Voice Chat las dibuja encima del minimapa: aquí van abajo a la derecha, donde no tapan nada. */
final class CarasVoz {
	/** Dónde las pone él, a contar desde arriba a la izquierda, y dónde van: un número negativo cuenta desde abajo a la derecha. */
	private static final int SUYO = 4, NUESTRO = -4;

	private CarasVoz() {
	}

	/** Solo se llama si está instalado. */
	static void registrar() {
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			try {
				var c = VoicechatClient.CLIENT_CONFIG;
				if (c != null && c.groupPlayerIconPosX.get() == SUYO && c.groupPlayerIconPosY.get() == SUYO) { // Si el jugador las ha movido, se quedan donde las puso.
					c.groupPlayerIconPosX.set(NUESTRO);
					c.groupPlayerIconPosY.set(NUESTRO);
				}
			} catch (LinkageError e) {
				CalvosCraft.LOG.warn("Esta versión de Simple Voice Chat no deja mover las caras de la llamada", e);
			}
		});
	}
}
