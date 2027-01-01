package gg.calvos.craft.juego;

import com.google.gson.Gson;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.Modpack;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lo que se lee en el chat al entrar, una línea al día como mucho: el evento de hoy o, si no hay, el próximo o un consejo.
 * Cuándo toca y qué va antes lo decide {@link Bienvenida}. Los consejos están en calvoscraft/consejos.json.
 */
final class Consejos {
	/** @param solo «java», «modpack» o «bedrock» si no es para todos; si no, null */
	private record Consejo(String texto, String boton, String orden, String solo) {
		boolean vale(ServerPlayer j) {
			return solo == null || switch (solo) {
				case "bedrock" -> Bedrock.es(j);
				case "modpack" -> Modpack.de(j) == Modpack.Estado.AL_DIA;
				default -> !Bedrock.es(j);
			};
		}
	}

	/** @param que lo que se añade después de la hora */
	private record Evento(LocalDateTime cuando, String nombre, String que, String orden) {
	}

	private static final List<Consejo> TODOS = leer();

	private Consejos() {
	}

	private static List<Consejo> leer() {
		try (var e = new InputStreamReader(Objects.requireNonNull(Consejos.class.getResourceAsStream("/calvoscraft/consejos.json")), StandardCharsets.UTF_8)) {
			return List.of(new Gson().fromJson(e, Consejo[].class));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** El que está en marcha o el siguiente de hoy. @return si lo ha dicho */
	static boolean evento(ServerPlayer j) {
		if (haceDias(j) < 1 || avisanYa()) {
			return false;
		}
		MutableComponent fiesta = Fiestas.aviso(j);
		if (fiesta != null) {
			anotar(j);
			enviar(j, fiesta, "Más información", Fiestas.orden());
			return true;
		}
		if (Caza.enMarcha()) {
			anotar(j);
			boolean tactil = Bedrock.es(j);
			enviar(j, Texto.destacado("evento", "&f&lNoche de caza &fen marcha hasta las &e" + Caza.hasta() + "&f. " + Caza.premio() + (tactil ? " " : " Escribe &e/caza &fy sigue la flecha. ")), tactil ? "Ver el camino" : null, "/caza");
			return true;
		}
		Evento e = proximo();
		if (e == null || !e.cuando.toLocalDate().equals(LocalDate.now(Economia.ZONA))) {
			return false;
		}
		anotar(j);
		decir(j, e);
		return true;
	}

	/**
	 * El próximo evento y un consejo, por turnos.
	 * @param regalo si tiene pendiente el de Ivy, que se recuerda los días que quedan libres
	 * @return si ha dicho algo
	 */
	static boolean consejo(ServerPlayer j, boolean regalo) {
		if (haceDias(j) < (regalo ? 2 : 1) || avisanYa()) {
			return false;
		}
		int turno = Parcelas.cuenta(j.getUUID()).consejos;
		Parcelas.cambiar(j.getUUID(), c -> c.consejos++);
		anotar(j);
		Evento e = turno % 2 == 0 ? null : proximo();
		if (e != null) {
			decir(j, e);
			return true;
		}
		List<Consejo> suyos = TODOS.stream().filter(c -> c.vale(j)).toList();
		Consejo c = suyos.get(turno / 2 % suyos.size());
		enviar(j, Texto.destacado("consejo", "&6Consejo: &f" + c.texto + " "), c.boton, c.orden);
		return true;
	}

	private static long haceDias(ServerPlayer j) {
		return Economia.hoy() - Parcelas.cuenta(j.getUUID()).diaConsejo;
	}

	private static void anotar(ServerPlayer j) {
		Parcelas.cambiar(j.getUUID(), c -> c.diaConsejo = Economia.hoy());
	}

	/** Hay algo tan cerca que ya se anuncia por su cuenta. */
	private static boolean avisanYa() {
		return !Marcador.apagado() && (Torneo.cerca() || Asalto.cerca()) || Concurso.fase() == Concurso.Fase.VOTAR;
	}

	private static Evento proximo() {
		List<Evento> l = new ArrayList<>();
		if (!Marcador.apagado()) {
			l.add(new Evento(Torneo.toca(), "Torneo", "Tres juegos seguidos. " + Torneo.premio(), "/juegos"));
			l.add(new Evento(Asalto.toca(), "Asalto del Rey Creeper", Asalto.premio(), "/juegos"));
		}
		l.add(new Evento(Caza.siguiente(), "Noche de caza", "Tres criaturas gigantes fuera de la ciudad. " + Caza.premio(), null));
		if (Concurso.seVotara()) {
			l.add(new Evento(Concurso.abre(), "Concurso de construcción", "Vota tu obra favorita y gana &e¤" + Concurso.VOTAR + "&f.", "/concurso"));
		}
		LocalDateTime ahora = LocalDateTime.now(Economia.ZONA);
		return l.stream().filter(e -> e.cuando.isAfter(ahora)).min(Comparator.comparing(Evento::cuando)).orElse(null);
	}

	/** El próximo evento, en una frase y sin colores, o null. */
	static String siguiente() {
		Evento e = proximo();
		return e == null ? null : (e.nombre + ", " + cuando(e) + " a las " + Asalto.RELOJ.format(e.cuando) + ". " + e.que).replaceAll("&[0-9a-fk-or]", "").replaceAll("¤(\\d+(?: \\d{3})*)", "$1 monedas");
	}

	private static String cuando(Evento e) {
		long dias = ChronoUnit.DAYS.between(LocalDate.now(Economia.ZONA), e.cuando.toLocalDate());
		String dia = e.cuando.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.of("es", "ES"));
		return dias == 0 ? "hoy" : dias == 1 ? "mañana" : dias < 7 ? "el " + dia : "el próximo " + dia;
	}

	private static void decir(ServerPlayer j, Evento e) {
		enviar(j, Texto.destacado("evento", "&f&l" + e.nombre + "&f, " + cuando(e) + " a las &e" + Asalto.RELOJ.format(e.cuando) + "&f. " + e.que + " "), "Más información", e.orden);
	}

	private static void enviar(ServerPlayer j, MutableComponent linea, String boton, String orden) {
		if (boton != null && orden != null) {
			linea.append(Texto.boton("&a[" + boton + "]", orden, "&7" + orden));
		}
		j.sendSystemMessage(linea);
	}
}
