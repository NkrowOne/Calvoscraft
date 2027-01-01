package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/**
 * Lo que Ivy publica en Discord por el servidor: la actualización, cuando ya está en marcha, y cada evento, poco antes de empezar.
 * Aquí solo se cuenta qué hay; el canal, a quién se menciona y si se publica se eligen en Discord. Lo envía {@link Central}, que no repite ningún aviso.
 */
public final class Anuncios {
	/** Segundos entre dos miradas al calendario, y los que se esperan desde el arranque para dar por buena la actualización. */
	private static final int CADA = 20, MARCHA = 60;
	/** Lo que se intenta entregar la actualización. */
	private static final Duration ENTREGA = Duration.ofDays(2);

	/**
	 * @param clave la de su imagen en Discord
	 * @param dura en minutos, o 0 si depende de la partida
	 * @param guia su apartado en la guía de la web
	 */
	private record Evento(String clave, String nombre, LocalDateTime empieza, int dura, String texto, String premio, String participar, String guia) {
		JsonObject datos() {
			JsonObject o = new JsonObject();
			o.addProperty("clave", clave);
			o.addProperty("nombre", nombre);
			o.addProperty("empieza", instante().getEpochSecond());
			if (dura > 0) {
				o.addProperty("dura", dura);
			}
			o.addProperty("texto", texto);
			o.addProperty("premio", premio);
			o.addProperty("participar", participar);
			o.addProperty("guia", guia);
			return o;
		}

		Instant instante() {
			return empieza.atZone(Economia.ZONA).toInstant();
		}
	}

	private static final Set<String> CONTADOS = new HashSet<>();
	private static ScheduledExecutorService reloj;

	private Anuncios() {
	}

	/** Con reloj propio: el servidor se detiene cuando no hay nadie dentro, y es entonces cuando más falta hace avisar en Discord. */
	public static void registrar() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			reloj = Executors.newSingleThreadScheduledExecutor(r -> Thread.ofPlatform().name("Anuncios").daemon().unstarted(r));
			reloj.scheduleWithFixedDelay(() -> s.execute(Anuncios::mirar), MARCHA, CADA, TimeUnit.SECONDS);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> reloj.shutdownNow());
	}

	private static void mirar() {
		contar("novedades:" + Novedades.id(), "novedades", Anuncios::novedades, Instant.now().plus(ENTREGA));
		LocalDateTime ahora = LocalDateTime.now(Economia.ZONA);
		for (Evento e : eventos()) {
			if (e.empieza.isAfter(ahora) && !e.empieza.isAfter(ahora.plusMinutes(Citas.ANTES)) && (!e.clave.equals("concurso") || Concurso.seVotara())) {
				contar("evento:" + e.clave + ":" + e.empieza, "evento", e::datos, e.instante());
			}
		}
	}

	private static void contar(String id, String tipo, Supplier<JsonObject> datos, Instant caduca) {
		if (CONTADOS.add(id)) {
			Central.avisar(tipo, id, datos.get(), caduca.toEpochMilli());
		}
	}

	/** La última actualización, tal como se lee con F1, y los eventos de la semana, para enseñar una muestra antes de activarlos. */
	private static JsonObject novedades() {
		JsonObject o = Novedades.ultima();
		JsonArray l = new JsonArray();
		eventos().forEach(e -> l.add(e.datos()));
		o.add("eventos", l);
		return o;
	}

	private static List<Evento> eventos() {
		List<Evento> l = new ArrayList<>();
		if (!Marcador.apagado()) {
			l.add(new Evento(
				"torneo", "Torneo de los viernes", Torneo.toca(), 0,
				"Tres juegos seguidos en los que se suman los puntos. Hacen falta al menos " + Torneo.MINIMO + " jugadores.",
				Torneo.participar() + " monedas por jugar los tres juegos. En total, el primero se lleva " + Texto.numero(Torneo.total(0)) + ", el segundo " + Texto.numero(Torneo.total(1)) + " y el tercero " + Texto.numero(Torneo.total(2)) + ", además de una tirada gratis en la Calvomática.",
				"entra en el servidor y pulsa **Participar** en el aviso, o escribe &e/juegos&f.", "torneo"
			));
			l.add(new Evento(
				"asalto", "Asalto del Rey Creeper", Asalto.toca(), 0,
				"Resistid las oleadas en el patio de la fortaleza y derrotad al Rey Creeper entre todos. El equipo está incluido.",
				Asalto.PARTICIPAR + " monedas, diamantes y experiencia por participar. Si vencéis al rey, " + Asalto.GANAR + " monedas para cada uno, una tirada gratis en la Calvomática, más objetos y quizá una pieza exclusiva: El Petardazo, el Manto real, el Trono del rey o Mechita.",
				"entra en el servidor y pulsa **Participar** en el aviso, o escribe &e/juegos&f.", "asalto-creeper"
			));
		}
		l.add(new Evento(
			"caza", "Noche de caza", Caza.siguiente(), Caza.DURA,
			"Tres criaturas gigantes aparecen fuera de la ciudad. Prepara tu equipo y reúne a tus amigos.",
			Caza.PARTICIPAR + " monedas por participar y " + Caza.MONEDAS + " más, con su trofeo, por cada criatura que ayudes a vencer: hasta " + Texto.numero(Caza.total()) + " en total.",
			"escribe &e/caza &fy sigue la flecha hasta la más cercana.", "noche-de-caza"
		));
		int obras = Concurso.obras().size();
		l.add(new Evento(
			"concurso", "Votación del concurso de construcción", Concurso.abre(), Concurso.DURA,
			"El tema de esta semana es " + Concurso.tema() + "." + (obras > 1 ? " Visita las " + obras + " obras presentadas y vota tu favorita." : " Visita las obras presentadas y vota tu favorita."),
			Concurso.VOTAR + " monedas por votar. Las tres obras más votadas ganan " + Texto.numero(Concurso.PREMIOS[0]) + ", " + Texto.numero(Concurso.PREMIOS[1]) + " y " + Texto.numero(Concurso.PREMIOS[2]) + " monedas.",
			"escribe &e/concurso &fpara visitar las obras y votar.", "concurso"
		));
		return l;
	}
}
