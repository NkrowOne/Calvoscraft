package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Lo que le ha pasado a alguien mientras no estaba. Se lee en la campana de «Mi perfil», también días después: el chat solo lo dice una vez, al entrar. */
final class Buzon {
	private static final int CABEN = 5;
	private static final long DIA = 24 * 60 * 60, DURAN = 14 * DIA;

	/** Lo guarda Gson en la cuenta de cada jugador. */
	static final class Recado {
		String figura, titulo, detalle, orden;
		long cuando;
		boolean visto;
	}

	private Buzon() {
	}

	/** Se lo guarda, si no está conectado o ha silenciado estos avisos: los demás lo leen en el momento. @param orden lo que abre al hacer clic */
	static void dejar(UUID id, String figura, String titulo, String detalle, String orden) {
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (j != null && Notificaciones.quiere(j, Notificaciones.Tipo.VENTAS)) {
			return;
		}
		Recado r = new Recado();
		r.figura = figura;
		r.titulo = titulo;
		r.detalle = Texto.de(detalle).getString();
		r.orden = orden;
		r.cuando = ahora();
		Parcelas.cambiar(id, c -> {
			c.buzon.addFirst(r);
			while (c.buzon.size() > CABEN) {
				c.buzon.removeLast();
			}
		});
		if (j == null) {
			Vinculos.buzon(id, titulo, detalle);
		}
	}

	private static long ahora() {
		return System.currentTimeMillis() / 1000;
	}

	/** Del más nuevo al más antiguo. */
	static List<Recado> de(UUID id) {
		return Parcelas.cuenta(id).buzon.stream().filter(r -> ahora() - r.cuando < DURAN).toList();
	}

	static int nuevos(UUID id) {
		return (int) de(id).stream().filter(r -> !r.visto).count();
	}

	static void vistos(UUID id) {
		if (nuevos(id) > 0) {
			Parcelas.cambiar(id, c -> c.buzon.forEach(r -> r.visto = true));
		}
	}

	static String hace(Recado r) {
		long horas = (ahora() - r.cuando) / 3600, dias = horas / 24;
		return horas < 1 ? "Hace un momento" : horas == 1 ? "Hace una hora" : dias < 1 ? "Hace " + horas + " horas" : dias == 1 ? "Hace un día" : "Hace " + dias + " días";
	}
}
