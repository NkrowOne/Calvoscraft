package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Vinculos.Aviso;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Qué avisos quiere cada jugador. De serie, todos; se eligen en «Mi perfil», Ajustes, «Notificaciones».
 * Al silenciar un tipo no sale nada en la pantalla ni suena. Lo que no debe perderse (una petición, un evento, un ataque a su base) le llega en una línea del chat.
 * Quien envía un aviso pregunta antes con {@link #quiere}, y él decide si lo que cuenta merece esa línea.
 */
public final class Notificaciones {
	private static final long HORA = 60 * 60_000L;

	/** Un aviso nuevo va en el tipo que le toque: no hace falta otro interruptor. */
	public enum Tipo {
		JUEGOS("juegos", "tnt", "Juegos y votaciones", "La votación de la próxima partida", "En el chat, el juego elegido", null),
		EVENTOS("clasificacion", "nether_star", "Eventos", "Torneo, asalto, caza y concurso", "En el chat, al empezar", Aviso.EVENTOS),
		AMIGOS("amigos", "player_head", "Amigos y peticiones", "Teletransportes, amistades y voz", "Las peticiones llegan al chat", null),
		BASE("base", "shield", "Mi base", "Intrusos y pirateos", "Los ataques llegan al chat", Aviso.BASE),
		VENTAS("paquetes", "barrel", "Ventas y paquetes", "Lo que vendes y lo que te envían", "Se guardan en tus avisos", Aviso.BUZON),
		LUGARES("descubre", "compass", "Lugares y progresos", "Lo que descubres y tus progresos", "Recibes las monedas sin aviso", null),
		JUGADORES("novedades", "gold_ingot", "Otros jugadores", "Sus premios, anuncios y visitas", "No aparecen", null),
		ENTRADA("bienvenida", "oak_door", "Consejos y pendientes", "Ideas en el chat y tus asuntos", "No aparecen", null);

		final String figura, icono, nombre, trae;
		/** Lo que pasa con ellos al silenciarlos. */
		final String calla;
		/** El mismo tipo, por mensaje privado en Discord; o null. */
		final Aviso discord;

		Tipo(String figura, String icono, String nombre, String trae, String calla, Aviso discord) {
			this.figura = figura;
			this.icono = icono;
			this.nombre = nombre;
			this.trae = trae;
			this.calla = calla;
			this.discord = discord;
		}

		String clave() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	private Notificaciones() {
	}

	/** Si hay que enseñárselo como siempre. Si no, ni tarjeta ni sonido: como mucho, una línea en el chat. */
	public static boolean quiere(ServerPlayer j, Tipo t) {
		return !silencio(j) && activado(j, t);
	}

	/** Lo que ha elegido, sin contar la hora de silencio. */
	static boolean activado(ServerPlayer j, Tipo t) {
		return !Parcelas.cuenta(j.getUUID()).silenciados.contains(t.clave());
	}

	/** Si ha silenciado todos durante una hora. */
	static boolean silencio(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).silencioHasta > System.currentTimeMillis();
	}

	/** «18:20» */
	static String hasta(ServerPlayer j) {
		return Asalto.RELOJ.format(Instant.ofEpochMilli(Parcelas.cuenta(j.getUUID()).silencioHasta).atZone(Economia.ZONA));
	}

	/** Lo que solo informa: si lo ha silenciado, no lo lee. */
	static void decir(ServerPlayer j, Tipo t, Component que) {
		if (quiere(j, t)) {
			j.sendSystemMessage(que);
		}
	}

	/** Lo mismo, a todos los que ya han entrado. */
	static void aTodos(Tipo t, Component que, Predicate<ServerPlayer> quienes) {
		CalvosCraft.servidor().getPlayerList().getPlayers().stream().filter(j -> Sesion.iniciada(j) && quienes.test(j)).forEach(j -> decir(j, t, que));
	}

	// ---- Elegirlos ----

	/** @param discord si es el mensaje privado de Ivy en lugar del aviso del juego */
	static void cambiar(ServerPlayer j, String clave, boolean discord) {
		Tipo t = Arrays.stream(Tipo.values()).filter(q -> q.clave().equals(clave)).findFirst().orElse(null);
		if (t == null) {
			return;
		}
		if (!discord) {
			Parcelas.cambiar(j.getUUID(), c -> {
				if (!c.silenciados.remove(clave)) {
					c.silenciados.add(clave);
				}
			});
			alMomento(j);
		} else if (t.discord != null && Vinculos.elegido(j, t.discord) != null) {
			Vinculos.elegir(j, t.discord);
		}
	}

	/** Cuántos ha silenciado, para el menú. */
	static int silenciados(ServerPlayer j) {
		return (int) Arrays.stream(Tipo.values()).filter(t -> !activado(j, t)).count();
	}

	/** Todos callados durante una hora, o deja de estarlo. */
	static void pausar(ServerPlayer j) {
		boolean estaba = silencio(j);
		Parcelas.cambiar(j.getUUID(), c -> c.silencioHasta = estaba ? 0 : System.currentTimeMillis() + HORA);
		alMomento(j);
	}

	/** Lo que tuviera a la vista de lo que acaba de silenciar. */
	private static void alMomento(ServerPlayer j) {
		if (!quiere(j, Tipo.ENTRADA)) {
			Recordatorio.dejar(j);
		}
	}
}
