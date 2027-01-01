package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AvisoPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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

	static int monedas(AdvancementType tipo) {
		return switch (tipo) {
			case TASK -> 20;
			case GOAL -> 50;
			case CHALLENGE -> 150;
		};
	}

	/** Los que pagan de una de las páginas de progresos de Minecraft: «story», «nether», «end», «adventure» o «husbandry». */
	static List<AdvancementHolder> de(String pagina) {
		AdvancementNode raiz = CalvosCraft.servidor().getAdvancements().tree().get(Identifier.withDefaultNamespace(pagina + "/root"));
		List<AdvancementHolder> l = new ArrayList<>();
		// Por niveles: primero, los que se consiguen antes.
		for (List<AdvancementNode> nivel = raiz == null ? List.of() : List.of(raiz); !nivel.isEmpty();) {
			nivel.stream().filter(n -> n.advancement().display().filter(f -> f.announceToChat()).isPresent()).forEach(n -> l.add(n.holder()));
			nivel = nivel.stream().flatMap(n -> StreamSupport.stream(n.children().spliterator(), false)).sorted(Comparator.comparing(n -> n.holder().id())).toList();
		}
		return l;
	}

	static boolean tiene(ServerPlayer j, AdvancementHolder logro) {
		return j.getAdvancements().getOrStartProgress(logro).isDone();
	}

	public static void hecho(ServerPlayer j, AdvancementHolder logro) {
		var ficha = logro.value().display().orElse(null);
		if (ficha == null || !ficha.announceToChat() || j.getUUID().equals(callado) || !Sesion.iniciada(j)) {
			return;
		}
		int monedas = monedas(ficha.type());
		// Las monedas se guardan al momento y los progresos, cada varios minutos: sin esto, tras un corte se pagaría dos veces.
		j.getAdvancements().save();
		Parcelas.anotar("Progresos", monedas);
		Parcelas.cambiar(j.getUUID(), c -> c.monedas += monedas);
		if (!Notificaciones.quiere(j, Notificaciones.Tipo.LUGARES)) {
			return;
		}
		if (ficha.showToast() && AvisosBedrock.puede(j) && AvisosBedrock.logro(j, logro, ficha, monedas)) {
			return;
		}
		// Con el modpack, lo que paga va en la tarjeta del propio logro.
		if (ficha.showToast() && Peticiones.avisar(j, new AvisoPayload(AvisoPayload.LOGRO + logro.id(), "", "", "", "+¤" + monedas, "", 1))) {
			return;
		}
		// Varios progresos seguidos se pisarían en la misma línea: se suman.
		int ahora = CalvosCraft.servidor().getTickCount();
		Racha r = RACHAS.get(j.getUUID());
		boolean sigue = r != null && ahora - r.cuando < JUNTOS;
		int suma = monedas + (sigue ? r.monedas : 0);
		RACHAS.put(j.getUUID(), new Racha(ahora, suma));
		j.sendSystemMessage(Texto.de("&e+¤" + suma + " &fpor " + (sigue ? "tus progresos" : "el progreso ")).append(sigue ? Component.empty() : Component.empty().append("«").append(ficha.title()).append("»")), true);
	}
}
