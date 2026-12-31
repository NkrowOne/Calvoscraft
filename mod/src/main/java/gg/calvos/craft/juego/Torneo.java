package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Campeon;
import gg.calvos.craft.juego.Partida.Tipo;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * El torneo de los viernes: tres juegos seguidos, con puntos en cada uno. Quien participa en uno queda apuntado al siguiente.
 * Cada juego paga lo mismo a todos los que participan; los tres primeros se llevan además monedas y una tirada gratis, y la figura de quien gana está en la plaza ({@link Campeon}) hasta el torneo siguiente.
 */
final class Torneo {
	private static final DayOfWeek DIA = DayOfWeek.FRIDAY;
	private static final LocalTime HORA = LocalTime.of(21, 0);
	/** Minutos antes con los que se avisa. En ese rato no se convoca solo ningún otro juego. */
	private static final int AVISO = 10;
	/** Lo que se espera, en minutos, si a la hora hay otra partida en marcha. */
	private static final int RETRASO = 20;
	static final int RONDAS = 3;
	/** Con cuántos empieza. Los juegos siguientes salen adelante con dos. */
	static final int MINIMO = 3;
	/** Lo que paga cada juego a quien participa, y lo que se añade al final a los tres primeros. No cuenta para el tope diario. */
	private static final int JUEGO = 100;
	private static final int[] PREMIOS = {700, 400, 200};
	private static final int PODIO = PREMIOS.length;
	private static final String MOTIVO = "Torneo";
	/** Los que valen: todos contra todos, y el de equipos. Al Rey Creeper se le vence entre todos. */
	private static final List<Tipo> JUEGOS = List.of(Tipo.CALVA, Tipo.DICE, Tipo.PATATA, Tipo.MENU, Tipo.BROCHA);
	/** Los puntos según el puesto; desde el cuarto, uno. */
	private static final int[] PUNTOS = {5, 3, 2};
	private static final int JUGAR = 1;
	private static final int EQUIPO_GANA = 3, EQUIPO_EMPATE = 2;
	/** Para probarlo sin esperar al viernes: minutos que faltan para el primero desde que arranca el servidor. */
	private static final int PRUEBA = Integer.getInteger("calvoscraft.torneo", -1);

	private static LocalDateTime toca;
	/** Quién sabe ya lo del siguiente: también se avisa a quien se conecta en los últimos minutos. */
	private static final Set<UUID> AVISADOS = new HashSet<>();
	/** Quién sabe ya que se está esperando a que haya bastantes. */
	private static final Set<UUID> ESPERAN = new HashSet<>();

	/** Los juegos de hoy, o ninguno si no hay torneo en marcha, y por cuál va, desde cero. */
	private static List<Tipo> juegos = List.of();
	private static int ronda;
	private static final Map<UUID, Integer> TANTOS = new LinkedHashMap<>();
	/** Cuántos juegos ha cobrado cada uno. */
	private static final Map<UUID, Integer> PARTICIPAN = new HashMap<>();
	/** Los que van a jugar el siguiente sin tener que apuntarse otra vez. */
	private static final Set<UUID> SIGUEN = new LinkedHashSet<>();

	private Torneo() {
	}

	private static LocalDateTime ahora() {
		return LocalDateTime.now(Economia.ZONA);
	}

	private static LocalDateTime siguiente(LocalDateTime desde) {
		LocalDateTime t = desde.toLocalDate().with(TemporalAdjusters.nextOrSame(DIA)).atTime(HORA);
		return t.isAfter(desde) ? t : t.plusWeeks(1);
	}

	static LocalDateTime toca() {
		if (toca == null) {
			toca = PRUEBA < 0 ? siguiente(ahora()) : ahora().plusMinutes(PRUEBA);
		}
		return toca;
	}

	static boolean enMarcha() {
		return !juegos.isEmpty();
	}

	/** Está en marcha o falta tan poco que otra partida lo retrasaría. */
	static boolean cerca() {
		return cerca(AVISO);
	}

	static boolean cerca(int minutos) {
		return enMarcha() || !ahora().plusMinutes(minutos).isBefore(toca());
	}

	/** Una vez por segundo. @return el juego que hay que convocar ya, o null */
	static Tipo tick(List<ServerPlayer> conectados, boolean libre) {
		if (enMarcha()) {
			return libre ? juegos.get(ronda) : null;
		}
		LocalDateTime ahora = ahora();
		if (ahora.isBefore(toca())) {
			if (cerca() && !Marcador.apagado()) {
				conectados.stream().filter(j -> AVISADOS.add(j.getUUID())).forEach(Torneo::avisar);
			}
			return null;
		}
		boolean sale = libre && !Marcador.apagado() && conectados.size() >= MINIMO;
		if (!sale && !Marcador.apagado() && !ahora.isAfter(toca.plusMinutes(libre ? Asalto.MARGEN : RETRASO))) {
			if (libre) {
				esperar(conectados);
			}
			return null;
		}
		toca = siguiente(ahora);
		AVISADOS.clear();
		ESPERAN.clear();
		if (!sale) {
			if (!Marcador.apagado()) {
				conectados.forEach(j -> Notificaciones.decir(j, Notificaciones.Tipo.EVENTOS, Texto.aviso("&fHoy no hay torneo: hacen falta al menos &e" + MINIMO + " personas&f.")));
			}
			return null;
		}
		// Tres seguidos de la lista, desde uno distinto cada semana: en cinco semanas salen las cinco ternas.
		int desde = (int) Math.floorMod(Economia.semana() / 7 * RONDAS, JUEGOS.size());
		juegos = List.of(JUEGOS.get(desde), JUEGOS.get((desde + 1) % JUEGOS.size()), JUEGOS.get((desde + 2) % JUEGOS.size()));
		ronda = 0;
		TANTOS.clear();
		PARTICIPAN.clear();
		SIGUEN.clear();
		return juegos.getFirst();
	}

	/** Es la hora y falta gente: se le dice una vez a cada uno. Hasta que {@link #toca} pase al viernes siguiente, {@link #cerca} impide que salga una votación o un globo. */
	private static void esperar(List<ServerPlayer> conectados) {
		var linea = Texto.destacado("evento", "&f&lTorneo&f. &e" + falta(conectados.size()) + " &fpara empezar. Esperamos hasta las &e" + Asalto.RELOJ.format(toca.plusMinutes(Asalto.MARGEN)) + "&f.");
		conectados.stream().filter(j -> ESPERAN.add(j.getUUID())).forEach(j -> Notificaciones.decir(j, Notificaciones.Tipo.EVENTOS, linea));
	}

	/** A quien ha silenciado los eventos le basta con la línea del comienzo, que trae el botón. */
	private static void avisar(ServerPlayer j) {
		if (!Notificaciones.quiere(j, Notificaciones.Tipo.EVENTOS)) {
			return;
		}
		var linea = Texto.destacado("evento", "&f&lTorneo &fa las &e" + Asalto.RELOJ.format(toca) + "&f: tres juegos seguidos. Hacen falta &e" + MINIMO + " personas&f. " + premio() + " ");
		j.sendSystemMessage(Bedrock.es(j) ? linea.append(Texto.de("Más información: &e/juegos")) : linea.append(Texto.boton("&a[Más información]", "/juegos", "&fAbre los Juegos del Calvo")));
		Juegos.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.2F);
	}

	/** Lo que se gana jugándolo entero, y lo más que se puede ganar. */
	static int participar() {
		return JUEGO * RONDAS;
	}

	/** Lo que se lleva en total quien queda en ese puesto, desde cero. */
	static int total(int puesto) {
		return participar() + PREMIOS[puesto];
	}

	/** Lo que se lee en los anuncios. */
	static String premio() {
		return "&fParticipa y gana &e¤" + participar() + "&f; el ganador se lleva &e¤" + total(0) + "&f.";
	}

	/** Cuántos tienen que entrar todavía para que empiece: «Falta 1 persona». */
	private static String falta(int hay) {
		int n = MINIMO - hay;
		return n == 1 ? "Falta 1 persona" : "Faltan " + n + " personas";
	}

	/** Lo que se lee en el menú de los juegos. */
	static String cuando() {
		int hay = Juegos.conectados().size();
		if (!ahora().isBefore(toca()) && hay < MINIMO) {
			return falta(hay);
		}
		LocalDate dia = toca().toLocalDate(), hoy = ahora().toLocalDate();
		return (dia.equals(hoy) ? "Hoy" : dia.equals(hoy.plusDays(1)) ? "Mañana" : "Viernes") + ", " + Asalto.RELOJ.format(toca);
	}

	/** «Torneo, 1 de 3» */
	static String cual() {
		return "Torneo, " + (ronda + 1) + " de " + RONDAS;
	}

	static boolean primera() {
		return ronda == 0;
	}

	/** Los que hacen falta para empezar el juego que se convoca. */
	static int hacenFalta() {
		return primera() ? MINIMO : 2;
	}

	static Collection<UUID> siguen() {
		return SIGUEN;
	}

	/** Quien se sale de una partida o se desconecta ya no va al siguiente juego; si vuelve, conserva sus puntos. */
	static void dejar(UUID id) {
		SIGUEN.remove(id);
	}

	/** @param puesto el de cada uno al terminar; quien gana, el 1 */
	static void puntuar(Map<UUID, Integer> puesto) {
		puesto.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(e -> sumar(e.getKey(), e.getValue() <= PUNTOS.length ? PUNTOS[e.getValue() - 1] : JUGAR));
	}

	static void puntuarEquipos(Collection<UUID> todos, Collection<UUID> ganan, boolean empate) {
		todos.forEach(id -> sumar(id, empate ? EQUIPO_EMPATE : ganan.contains(id) ? EQUIPO_GANA : JUGAR));
	}

	/** Paga el juego que acaba de terminar. @return lo que ha cobrado cada uno */
	static Map<UUID, Integer> pagar(Collection<UUID> participan) {
		Map<UUID, Integer> cobran = new HashMap<>();
		participan.forEach(id -> cobran.put(id, JUEGO));
		participan.forEach(id -> PARTICIPAN.merge(id, 1, Integer::sum));
		Parcelas.repartir(cobran, MOTIVO);
		return cobran;
	}

	private static void sumar(UUID id, int puntos) {
		TANTOS.merge(id, puntos, Integer::sum);
		SIGUEN.add(id);
	}

	/** De más a menos puntos. Si empatan, va delante quien sumó antes: en el primer juego se apuntan por su puesto. */
	private static List<UUID> orden() {
		List<UUID> l = new ArrayList<>(TANTOS.keySet());
		l.sort((a, b) -> TANTOS.get(b) - TANTOS.get(a));
		return l;
	}

	private static String puntos(int n) {
		return n + (n == 1 ? " punto" : " puntos");
	}

	/** «1.º Ana, 8 · 2.º Luis, 6 · 3.º Eva, 5» */
	private static String cabeza(List<UUID> orden) {
		List<String> l = new ArrayList<>();
		for (int i = 0; i < Math.min(PODIO, orden.size()); i++) {
			l.add("&6" + (i + 1) + ".º &f" + Parcelas.nombre(orden.get(i)) + ", &e" + TANTOS.get(orden.get(i)));
		}
		return String.join(" &7· ", l);
	}

	/** Lo que lee cada uno al acabar un juego, ya con sus puntos. */
	static void clasificacion(ServerPlayer j) {
		List<UUID> l = orden();
		int i = l.indexOf(j.getUUID());
		j.sendSystemMessage(Texto.aviso("&6Torneo&f: " + cabeza(l) + (i >= PODIO ? "&f. Vas &e" + (i + 1) + ".º&f, con &e" + puntos(TANTOS.get(l.get(i))) : "") + "&f."));
	}

	/** Todos han vuelto a la ciudad después de un juego. */
	static void pasar() {
		if (++ronda >= RONDAS) {
			terminar();
			return;
		}
		for (UUID id : SIGUEN) {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (j != null) {
				var linea = Texto.aviso("&fSiguiente juego del torneo: &6" + juegos.get(ronda).nombre + "&f. Ya estás dentro. ");
				j.sendSystemMessage(Bedrock.es(j) ? linea.append(Texto.de("Para dejarlo: &e/juegos salir")) : linea.append(Texto.boton("&c[Dejar el torneo]", "/juegos salir", "&fConservas los puntos que tienes")));
			}
		}
	}

	/** No hay bastantes para el juego que se había convocado. */
	static void sinGente(List<ServerPlayer> van) {
		if (primera()) {
			van.forEach(j -> j.sendSystemMessage(Texto.aviso("&fEl torneo necesita al menos &e" + MINIMO + " personas&f. El próximo será el viernes.")));
			cancelar();
		} else {
			terminar();
		}
	}

	/** Se corta sin premios: no ha llegado a empezar, se apaga el servidor o lo manda un administrador. */
	static void cancelar() {
		juegos = List.of();
		ronda = 0;
		TANTOS.clear();
		PARTICIPAN.clear();
		SIGUEN.clear();
	}

	private static void terminar() {
		List<UUID> l = orden();
		var lista = CalvosCraft.servidor().getPlayerList();
		if (l.isEmpty()) {
			cancelar();
			return;
		}
		UUID gana = l.getFirst();
		String nombre = Parcelas.nombre(gana);
		Feria.campeon(gana);
		ServerPlayer campeon = lista.getPlayer(gana);
		var textura = campeon == null ? null : campeon.getGameProfile().properties().get("textures").stream().findFirst().orElse(null);
		Parcelas.Cuenta c = Parcelas.cuenta(gana);
		Marcador.ganaTorneo(gana, textura == null ? c.aspecto : textura.value(), textura == null ? c.firma : textura.signature());
		Notificaciones.aTodos(Notificaciones.Tipo.EVENTOS, Texto.destacado("evento", "&f&l" + nombre + " &fgana el torneo. Se lleva &e¤" + (PREMIOS[0] + JUEGO * PARTICIPAN.getOrDefault(gana, 0)) + " &fy su figura estará en la plaza hasta el próximo."), j -> true);
		for (int i = 0; i < l.size(); i++) {
			UUID id = l.get(i);
			ServerPlayer j = lista.getPlayer(id);
			boolean podio = i < PODIO;
			int premio = podio ? PREMIOS[i] : 0;
			String queda = "&6" + (i + 1) + ".º puesto &fen el torneo, con &e" + puntos(TANTOS.get(id)) + "&f." + (podio ? " &e+¤" + premio + " &fy &duna tirada gratis &fen la Calvomática." : "");
			if (podio) {
				Parcelas.cambiar(id, x -> {
					x.fichas++;
					x.monedas += premio;
					Parcelas.anotar(MOTIVO, premio);
					if (j == null) {
						x.avisos.add(queda);
					}
				});
			}
			if (j != null) {
				j.sendSystemMessage(Texto.aviso(queda));
				if (!SIGUEN.contains(id)) { // El resto acaba de leerlo, al terminar el último juego.
					j.sendSystemMessage(Texto.aviso("&6Torneo&f: " + cabeza(l) + "&f."));
				}
				Juegos.titulo(j, i == 0 ? "&6&l¡Has ganado!" : "&f&l" + (i + 1) + ".º puesto", (i == 0 ? "&fEl torneo es tuyo" : "&fGana &e" + nombre) + (podio ? " &7· &e+¤" + premio : ""), 5, 70, 15);
				Juegos.sonar(j, i == 0 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 0.8F, 1);
			}
		}
		Campeon.estrenar(CalvosCraft.servidor().overworld());
		Discord.ivy("🏆 **" + nombre + "** ha ganado el torneo de los Juegos del Calvo");
		CalvosCraft.LOG.info("Torneo: gana {} con {} puntos entre {}", nombre, TANTOS.get(gana), l.size());
		cancelar();
	}
}
