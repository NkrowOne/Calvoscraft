package gg.calvos.craft.juego;

import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

/** Monedas por los progresos del juego, una sola vez cada uno: explorar también paga la segunda parcela. */
public final class Logros {
	private static UUID callado;

	private Logros() {
	}

	/** Mientras dura la acción, sus progresos no pagan ni avisan. */
	static void callar(UUID id, Runnable accion) {
		callado = id;
		accion.run();
		callado = null;
	}

	public static void hecho(ServerPlayer j, AdvancementHolder logro) {
		var ficha = logro.value().display().orElse(null);
		if (ficha == null || !ficha.announceToChat() || j.getUUID().equals(callado) || !Sesion.iniciada(j)) {
			return;
		}
		int monedas = switch (ficha.type()) {
			case TASK -> 20;
			case GOAL -> 50;
			case CHALLENGE -> 150;
		};
		Parcelas.cambiar(j.getUUID(), c -> c.monedas += monedas);
		j.sendSystemMessage(Texto.de("&e+" + monedas + " monedas"), true);
	}
}
