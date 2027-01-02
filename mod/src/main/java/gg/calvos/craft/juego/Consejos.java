package gg.calvos.craft.juego;

import com.google.gson.Gson;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lo que el chat va contando de lo que se puede hacer en el servidor: una línea cada media hora de juego, a cada jugador la suya.
 * Al entrar, el evento de hoy o, si no hay, el próximo o una de esas líneas; cuándo toca y qué va antes lo decide {@link Bienvenida}.
 * Las líneas están en calvoscraft/consejos.json, en el orden en que salen: primero las de lo que aún no ha probado, y ninguna se repite hasta que han salido las demás.
 */
public final class Consejos {
	/** Minutos de juego entre una línea y la siguiente, y los que pasan desde la entrada hasta la primera. */
	private static final int CADA = Integer.getInteger("calvoscraft.consejos", 30), RESPIRO = Math.min(CADA, 10);
	private static final int MIRA = 5 * 20, MINUTO = 60 * 20;
	private static final long UN_DIA = 24 * 60 * 60_000L;

	/**
	 * @param clave con la que se guarda quién la ha leído: no debe cambiar
	 * @param solo «java», «modpack» o «bedrock» si no es para todos; si no, null
	 * @param si a quién le sirve (ver {@link #leSirve}), o null si a todos
	 * @param lugar el de {@link Descubre} que cuenta como probado al visitarlo, o null
	 * @param usa los comandos que cuentan como haberlo probado; si es null, el del botón
	 * @param cada los recordatorios: pasan delante, y estos son los días que se dejan entre uno y el siguiente. Como mucho, uno al día entre todos
	 */
	private record Consejo(String clave, String icono, String titulo, String texto, String boton, String orden, String solo, String si, String lugar, List<String> usa, int[] cada) {
		boolean vale(ServerPlayer j) {
			return (solo == null || switch (solo) {
				case "bedrock" -> Bedrock.es(j);
				case "modpack" -> Modpack.de(j) == Modpack.Estado.AL_DIA;
				default -> !Bedrock.es(j);
			}) && (si == null || leSirve(j.getUUID(), si));
		}

		Stream<String> ordenes() {
			return usa != null ? usa.stream() : Stream.ofNullable(orden).map(o -> o.substring(1));
		}

		boolean probado(ServerPlayer j) {
			return Parcelas.cuenta(j.getUUID()).probados.contains(clave) || lugar != null && Descubre.conoce(j, lugar);
		}
	}

	/** Cuántas veces ha leído una línea y qué día fue la última. Lo guarda Gson en la cuenta de cada jugador. */
	static final class Leido {
		int veces;
		long dia;
	}

	private static final List<Consejo> TODOS = leer();
	/** Por comando, lo que se da por probado al usarlo. */
	private static final Map<String, Set<String>> PRUEBAN = new HashMap<>();
	/** Desde cuándo puede leer una línea quien está dentro. */
	private static final Map<UUID, Integer> DESDE = new HashMap<>();

	static {
		TODOS.forEach(c -> c.ordenes().forEach(o -> PRUEBAN.computeIfAbsent(o, k -> new HashSet<>()).add(c.clave)));
	}

	private Consejos() {
	}

	private static boolean leSirve(UUID id, String si) {
		return switch (si) {
			case "discord" -> Vinculos.premioPendiente(id);
			case "amigo" -> Parcelas.cuenta(id).invitados.isEmpty();
			case "parcela" -> !Parcelas.de(id).isEmpty();
			case "sin_parcela" -> Parcelas.de(id).isEmpty();
			case "sin_vincular" -> Cuentas.bedrock(id) == null;
			case "juegos" -> !Marcador.apagado();
			default -> throw new IllegalStateException("consejos.json: no existe «" + si + "»");
		};
	}

	/** Las cifras salen del código: en el archivo van como {discord}. */
	private static Map<String, Integer> cifras() {
		return Map.ofEntries(
			Map.entry("discord", Vinculos.PREMIO), Map.entry("amigo", Invitados.PAGA), Map.entry("juegos", Juegos.PAGA_GANAR), Map.entry("sello", Recorrido.PAGA), Map.entry("tirada", Calvomatica.PRECIO),
			Map.entry("jornal", Jornal.PAGA), Map.entry("jefe", JefeMazmorra.PAGA), Map.entry("obra", Concurso.PARTICIPAR), Map.entry("concurso", Concurso.PREMIOS[0]), Map.entry("mochila", Mochila.PRECIOS[0]),
			Map.entry("tesoro", Tesoros.PAGA), Map.entry("globo", Carga.PREMIO), Map.entry("lugar", Descubre.PAGA), Map.entry("tapa", Barra.desde())
		);
	}

	private static List<Consejo> leer() {
		try (var e = Objects.requireNonNull(Consejos.class.getResourceAsStream("/calvoscraft/consejos.json"))) {
			String t = new String(e.readAllBytes(), StandardCharsets.UTF_8);
			for (var c : cifras().entrySet()) {
				t = t.replace("{" + c.getKey() + "}", Texto.numero(c.getValue()));
			}
			if (t.matches("(?s).*\\{[a-z]+}.*")) {
				throw new IllegalStateException("consejos.json: una cifra no está en la lista");
			}
			return List.of(new Gson().fromJson(t, Consejo[].class));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	// ---- Mientras juega ----

	static void entrar(ServerPlayer j) {
		DESDE.put(j.getUUID(), CalvosCraft.servidor().getTickCount() + RESPIRO * MINUTO);
	}

	static void salir(UUID id) {
		DESDE.remove(id);
	}

	/** Ha usado un comando, escrito o con un botón. */
	public static void usar(ServerPlayer j, String raiz, String parte) {
		for (String o : new String[] {raiz, raiz + " " + parte}) {
			Set<String> claves = PRUEBAN.get(o);
			if (claves != null && !Parcelas.cuenta(j.getUUID()).probados.containsAll(claves)) {
				Parcelas.cambiar(j.getUUID(), c -> c.probados.addAll(claves));
			}
		}
	}

	/** Espera a que no esté en una partida, en combate o con un menú abierto, y calla si ya se está anunciando un evento. */
	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % MIRA != 0 || avisanYa()) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (s.getTickCount() >= DESDE.getOrDefault(j.getUUID(), Integer.MAX_VALUE) && Rango.tranquilo(j) && j.isAlive() && j.containerMenu == j.inventoryMenu
				&& Economia.activo(j) - Parcelas.cuenta(j.getUUID()).consejoEn >= CADA && Notificaciones.quiere(j, Notificaciones.Tipo.ENTRADA)) {
				Consejo c = siguiente(j);
				if (c != null) {
					decir(j, c);
				}
			}
		}
	}

	private static Leido leido(ServerPlayer j, Consejo c) {
		return Parcelas.cuenta(j.getUUID()).consejosLeidos.getOrDefault(c.clave, new Leido());
	}

	/** La que toca: un recordatorio, si han pasado sus días, o la menos leída; entre iguales, antes lo que no ha probado. */
	private static Consejo siguiente(ServerPlayer j) {
		List<Consejo> suyos = TODOS.stream().filter(c -> c.vale(j)).toList();
		long hoy = Economia.hoy();
		// El primer día bastante tiene con conocer el servidor.
		if (System.currentTimeMillis() - Antiguedad.alta(j.getUUID()) >= UN_DIA && suyos.stream().noneMatch(c -> c.cada != null && leido(j, c).dia == hoy)) {
			for (Consejo c : suyos) {
				Leido l = leido(j, c);
				if (c.cada != null && (l.veces == 0 || hoy - l.dia >= c.cada[Math.min(l.veces, c.cada.length) - 1])) {
					return c;
				}
			}
		}
		return suyos.stream().filter(c -> c.cada == null).min(Comparator.<Consejo>comparingInt(c -> leido(j, c).veces).thenComparing(c -> c.probado(j))).orElse(null);
	}

	private static void decir(ServerPlayer j, Consejo c) {
		int ahora = Economia.activo(j);
		Parcelas.cambiar(j.getUUID(), q -> {
			Leido l = q.consejosLeidos.computeIfAbsent(c.clave, k -> new Leido());
			l.veces++;
			l.dia = Economia.hoy();
			q.consejoEn = ahora;
		});
		enviar(j, Texto.destacado(c.icono == null ? "consejo" : c.icono, "&6&l" + c.titulo + " &f" + c.texto + " "), c.boton, c.orden);
	}

	// ---- Al entrar ----

	/** El que está a punto de empezar, el que está en marcha o el siguiente de hoy. @return si lo ha dicho */
	static boolean evento(ServerPlayer j) {
		if (Citas.recordar(j)) {
			return true;
		}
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
		Citas.Cita e = proximo();
		if (e == null || !e.cuando().toLocalDate().equals(LocalDate.now(Economia.ZONA))) {
			return false;
		}
		anotar(j);
		decir(j, e);
		return true;
	}

	/**
	 * El próximo evento y una de las líneas, por turnos.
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
		Citas.Cita e = turno % 2 == 0 ? null : proximo();
		if (e != null) {
			decir(j, e);
			return true;
		}
		Consejo c = siguiente(j);
		if (c != null) {
			decir(j, c);
		}
		return c != null;
	}

	private static long haceDias(ServerPlayer j) {
		return Economia.hoy() - Parcelas.cuenta(j.getUUID()).diaConsejo;
	}

	private static void anotar(ServerPlayer j) {
		Parcelas.cambiar(j.getUUID(), c -> c.diaConsejo = Economia.hoy());
	}

	/** Hay algo tan cerca que ya se anuncia por su cuenta. */
	private static boolean avisanYa() {
		return Citas.cerca() || !Marcador.apagado() && (Torneo.cerca() || Asalto.cerca()) || Concurso.fase() == Concurso.Fase.VOTAR;
	}

	private static Citas.Cita proximo() {
		return Citas.lista().stream().findFirst().orElse(null);
	}

	/** El próximo evento, en una frase y sin colores, o null. */
	static String siguiente() {
		Citas.Cita e = proximo();
		return e == null ? null : (e.nombre() + ", " + cuando(e) + " a las " + Asalto.RELOJ.format(e.cuando()) + ". " + e.que()).replaceAll("&[0-9a-fk-or]", "").replaceAll("¤(\\d+(?: \\d{3})*)", "$1 monedas");
	}

	private static String cuando(Citas.Cita e) {
		long dias = ChronoUnit.DAYS.between(LocalDate.now(Economia.ZONA), e.cuando().toLocalDate());
		String dia = e.cuando().getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.of("es", "ES"));
		return dias == 0 ? "hoy" : dias == 1 ? "mañana" : dias < 7 ? "el " + dia : "el próximo " + dia;
	}

	private static void decir(ServerPlayer j, Citas.Cita e) {
		enviar(j, Texto.destacado("evento", "&f&l" + e.nombre() + "&f, " + cuando(e) + " a las &e" + Asalto.RELOJ.format(e.cuando()) + "&f. " + e.que() + " "), e.boton(), e.orden());
	}

	private static void enviar(ServerPlayer j, MutableComponent linea, String boton, String orden) {
		if (boton != null && orden != null) {
			linea.append(Texto.boton("&a[" + boton + "]", orden, "&7" + orden));
		}
		j.sendSystemMessage(linea);
	}
}
