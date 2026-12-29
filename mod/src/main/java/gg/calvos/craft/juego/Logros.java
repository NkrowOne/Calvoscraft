package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Monedas por los progresos del juego, una sola vez cada uno: explorar también paga la segunda parcela. */
public final class Logros {
	/** Lo que dura a la vista el aviso anterior. */
	private static final int JUNTOS = 60;

	private record Racha(int cuando, int monedas) {
	}

	private static final Map<UUID, Racha> RACHAS = new HashMap<>();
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
		Parcelas.anotar("Progresos", monedas);
		Parcelas.cambiar(j.getUUID(), c -> c.monedas += monedas);
		// Varios progresos seguidos se pisarían en la misma línea: se suman.
		int ahora = CalvosCraft.servidor().getTickCount();
		Racha r = RACHAS.get(j.getUUID());
		boolean sigue = r != null && ahora - r.cuando < JUNTOS;
		int suma = monedas + (sigue ? r.monedas : 0);
		RACHAS.put(j.getUUID(), new Racha(ahora, suma));
		j.sendSystemMessage(Texto.de("&e+" + suma + " monedas &fpor " + (sigue ? "tus progresos" : "el progreso ")).append(sigue ? Component.empty() : Component.empty().append("«").append(ficha.title()).append("»")), true);
	}
}
