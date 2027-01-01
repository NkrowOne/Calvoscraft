package gg.calvos.craft.juego;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * Los eventos con hora fija y su recordatorio en el chat: una línea media hora antes y otra, más corta, poco antes de empezar.
 * Quien entra en ese rato lee la primera; la segunda se le ahorra si acaba de leerla. A quien ha silenciado los eventos le basta con la línea del comienzo, que da cada evento.
 * Un evento nuevo es una línea en {@link #lista}: de ahí salen también los avisos de la entrada ({@link Consejos}) y lo que Ivy sabe del próximo.
 */
public final class Citas {
	/** Minutos antes con los que se recuerda. El primero vale también para Discord ({@link Anuncios}). */
	static final int ANTES = 30;
	private static final int ULTIMO = 10;
	/** Minutos que pasan, como poco, entre las dos líneas que lee una misma persona. */
	private static final int SEPARADAS = 10;

	/**
	 * @param que lo que se cuenta después de la hora, con su premio
	 * @param breve lo que se añade en la segunda línea: qué hacer ya
	 * @param quienes a quién le sirve
	 */
	record Cita(LocalDateTime cuando, String nombre, String que, String breve, String boton, String orden, Predicate<ServerPlayer> quienes) {
		private String id() {
			return this.nombre + this.cuando;
		}
	}

	/** Cuándo leyó cada uno la primera línea de cada cita, y quiénes han leído ya la segunda. */
	private static final Map<String, Map<UUID, LocalDateTime>> AVISADOS = new HashMap<>();
	private static final Map<String, Set<UUID>> ULTIMOS = new HashMap<>();

	private Citas() {
	}

	private static LocalDateTime ahora() {
		return LocalDateTime.now(Economia.ZONA);
	}

	/** Las que faltan por empezar, de la más cercana a la más lejana. */
	static List<Cita> lista() {
		List<Cita> l = new ArrayList<>();
		if (!Marcador.apagado()) {
			l.add(new Cita(Torneo.toca(), "Torneo", "Tres juegos seguidos, desde &e" + Torneo.MINIMO + " jugadores&f. " + Torneo.premio(), "Cuando empiece, recibirás la invitación para participar.", "Más información", "/juegos eventos", j -> true));
			l.add(new Cita(Asalto.toca(), "Asalto del Rey Creeper", Asalto.premio(), "Cuando empiece, recibirás la invitación para participar.", "Más información", "/juegos eventos", j -> true));
		}
		l.add(new Cita(Caza.siguiente(), "Noche de caza", "Tres criaturas gigantes fuera de la ciudad. " + Caza.premio(), "Prepara tu equipo y reúne a tus amigos.", "Más información", "/juegos eventos", j -> true));
		if (Concurso.seVotara()) {
			l.add(new Cita(Concurso.abre(), "Concurso de construcción", "Vota tu obra favorita y gana &e¤" + Concurso.VOTAR + "&f.", "Visita las obras y elige tu favorita.", "Ver las obras", "/concurso", Concurso::recuerda));
		}
		Cita fiesta = Fiestas.cita();
		if (fiesta != null) {
			l.add(fiesta);
		}
		LocalDateTime ahora = ahora();
		return l.stream().filter(c -> c.cuando.isAfter(ahora)).sorted(Comparator.comparing(Cita::cuando)).toList();
	}

	/** Las que se están recordando. */
	private static List<Cita> cercanas() {
		LocalDateTime tope = ahora().plusMinutes(ANTES);
		return lista().stream().filter(c -> !c.cuando.isAfter(tope)).toList();
	}

	static boolean cerca() {
		return !cercanas().isEmpty();
	}

	/** Una vez por segundo. En una partida, o recién llegado, espera. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % 20 != 0) {
			return;
		}
		List<Cita> l = cercanas();
		if (l.isEmpty()) {
			AVISADOS.clear();
			ULTIMOS.clear();
			return;
		}
		for (ServerPlayer j : Juegos.conectados()) {
			if (!Bienvenida.ocupada(j) && !Bienvenida.reciente(j) && !Juegos.juega(j)) {
				l.forEach(c -> recordar(j, c));
			}
		}
	}

	/** Al entrar. @return si le ha recordado alguna */
	static boolean recordar(ServerPlayer j) {
		boolean dicho = false;
		for (Cita c : cercanas()) {
			dicho |= recordar(j, c);
		}
		return dicho;
	}

	private static boolean recordar(ServerPlayer j, Cita c) {
		if (!Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS) || !c.quienes.test(j)) {
			return false;
		}
		LocalDateTime ahora = ahora(), antes = AVISADOS.computeIfAbsent(c.id(), k -> new HashMap<>()).putIfAbsent(j.getUUID(), ahora);
		if (antes == null) {
			decir(j, c, "&f, a las &e" + Asalto.RELOJ.format(c.cuando) + "&f. " + c.que);
			Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.2F);
			return true;
		}
		if (c.cuando.isAfter(ahora.plusMinutes(ULTIMO)) || antes.plusMinutes(SEPARADAS).isAfter(ahora) || !ULTIMOS.computeIfAbsent(c.id(), k -> new HashSet<>()).add(j.getUUID())) {
			return false;
		}
		decir(j, c, "&f. " + c.breve);
		return true;
	}

	/** Lo que falta se dice en minutos: quien juega desde otro país no tiene que calcular la hora. */
	private static void decir(ServerPlayer j, Cita c, String resto) {
		long faltan = Math.max(1, Math.ceilDiv(Duration.between(ahora(), c.cuando).toSeconds(), 60));
		j.sendSystemMessage(Texto.destacado("evento", "&f&l" + c.nombre + " &fen &e" + faltan + (faltan == 1 ? " minuto" : " minutos") + resto + " ").append(Texto.boton("&a[" + c.boton + "]", c.orden, "&7" + c.orden)));
	}
}
