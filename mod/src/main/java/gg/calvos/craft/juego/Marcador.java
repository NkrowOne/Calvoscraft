package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Los puntos de los Juegos del Calvo: la clasificación de cada semana, quién la ganó y lo que se ha cobrado hoy. */
final class Marcador {
	/** Lo más que se gana jugando en un día. */
	static final int TOPE = 300;
	/** Lo que recibe quien gana la semana, y cuántos tienen que haber jugado para que haya premio. */
	static final int PREMIO = 300;
	private static final int MINIMO = 3;
	private static final int CADA = 10 * 20;
	/** El título de quien ganó la semana pasada. Lo tiene hasta el lunes siguiente. */
	static final Caprichos.Capricho MAQUINA = new Caprichos.Capricho("maquina", "Máquina", 0, 0xFF8AC4);

	static final class Marca {
		UUID quien;
		/** Los demás, si es la marca de un grupo. */
		List<UUID> con = new ArrayList<>();
		int valor;
	}

	/** Se guarda con lo demás, en datos.json. */
	static final class Estado {
		long semana;
		Map<UUID, Integer> puntos = new HashMap<>();
		Map<UUID, Integer> victorias = new HashMap<>();
		UUID campeon;
		/** El título que llevaba antes de ganar, para devolvérselo. */
		String antes;
		boolean avisado;
		Map<String, Marca> marcas = new TreeMap<>();
		/** La mejor de cada uno, por el juego. */
		Map<String, Map<UUID, Integer>> propias = new TreeMap<>();
		long dia;
		Map<UUID, Integer> cobrado = new HashMap<>();
		boolean apagado;
		/** Los que tienen la corona del Rey Creeper. */
		Set<UUID> coronas = new HashSet<>();
		/** El lunes de la semana del último asalto y quién se ha llevado ya su premio. */
		long asalto;
		Set<UUID> asaltados = new HashSet<>();
		/** Quien ganó el último torneo, con el aspecto que tenía ese día. */
		UUID torneo;
		String torneoAspecto;
		String torneoFirma;
		/** Cuándo aterrizó el último globo de carga. */
		long globo;
	}

	private Marcador() {
	}

	private static Estado estado() {
		return Parcelas.juegos();
	}

	static boolean apagado() {
		return estado().apagado;
	}

	static void apagar(boolean apagado) {
		estado().apagado = apagado;
		Parcelas.guardar();
	}

	/** Lo que de verdad se lleva, sin pasar del tope del día. Hay que guardar después. */
	private static int cobrar(UUID id, int monedas) {
		Estado e = estado();
		if (e.dia != Economia.hoy()) {
			e.dia = Economia.hoy();
			e.cobrado.clear();
		}
		int n = Math.max(0, Math.min(monedas, TOPE - e.cobrado.getOrDefault(id, 0)));
		e.cobrado.merge(id, n, Integer::sum);
		return n;
	}

	/** Lo que se le puede prometer de ese premio: lo que aún le cabe hoy. */
	static int cabe(UUID id, int monedas) {
		Estado e = estado();
		return Math.clamp(TOPE - (e.dia == Economia.hoy() ? e.cobrado.getOrDefault(id, 0) : 0), 0, monedas);
	}

	/** El premio en monedas del globo de carga, dentro del mismo tope del día. @return lo que cobra */
	static int carga(UUID id, int monedas) {
		int n = cobrar(id, monedas);
		Parcelas.repartir(Map.of(id, n), "Globo de carga");
		return n;
	}

	/** Lo que gana cada uno en una partida. @return las monedas que ha cobrado cada uno */
	static Map<UUID, Integer> repartir(Map<UUID, Integer> puntos, Map<UUID, Integer> monedas, List<UUID> ganan) {
		cambiarDeSemana();
		Estado e = estado();
		puntos.forEach((id, n) -> e.puntos.merge(id, n, Integer::sum));
		ganan.forEach(id -> e.victorias.merge(id, 1, Integer::sum));
		Map<UUID, Integer> cobran = new HashMap<>();
		monedas.forEach((id, n) -> cobran.put(id, cobrar(id, n)));
		Parcelas.repartir(cobran, "Juegos del Calvo");
		return cobran;
	}

	/** La mejor marca de alguien, o 0. */
	static int propia(String juego, UUID quien) {
		Marca m = marca(juego);
		return Math.max(estado().propias.getOrDefault(juego, Map.of()).getOrDefault(quien, 0), m != null && m.quien.equals(quien) ? m.valor : 0);
	}

	/** @return si es la mejor marca de todos */
	static boolean marcar(String juego, UUID quien, int valor) {
		return marcar(juego, List.of(quien), valor);
	}

	/** La marca de un grupo, a nombre de todos. @return si es la mejor marca de todos */
	static boolean marcar(String juego, List<UUID> quienes, int valor) {
		for (UUID quien : quienes) {
			if (valor > propia(juego, quien)) {
				estado().propias.computeIfAbsent(juego, k -> new HashMap<>()).put(quien, valor);
				Parcelas.guardar();
			}
		}
		Marca m = estado().marcas.get(juego);
		if (m != null && m.valor >= valor) {
			return false;
		}
		m = new Marca();
		m.quien = quienes.getFirst();
		m.con = new ArrayList<>(quienes.subList(1, quienes.size()));
		m.valor = valor;
		estado().marcas.put(juego, m);
		Parcelas.guardar();
		return true;
	}

	static boolean corona(UUID id) {
		return estado().coronas.contains(id);
	}

	/** @return si no la tenía */
	static boolean coronar(UUID id) {
		boolean nueva = estado().coronas.add(id);
		if (nueva) {
			Parcelas.guardar();
		}
		return nueva;
	}

	static boolean asaltado(UUID id) {
		return estado().asalto == Economia.semana() && estado().asaltados.contains(id);
	}

	/** @return si es el primer asalto que juega esta semana */
	static boolean asaltar(UUID id) {
		Estado e = estado();
		if (e.asalto != Economia.semana()) {
			e.asalto = Economia.semana();
			e.asaltados.clear();
		}
		boolean nuevo = e.asaltados.add(id);
		if (nuevo) {
			Parcelas.guardar();
		}
		return nuevo;
	}

	static Marca marca(String juego) {
		return estado().marcas.get(juego);
	}

	/** De quién es: «Ana», «Ana y Luis» o «Ana, Luis y Eva». */
	static String quienes(Marca m) {
		String nombres = Parcelas.nombre(m.quien);
		for (int i = 0; i < m.con.size(); i++) {
			nombres += (i == m.con.size() - 1 ? " y " : ", ") + Parcelas.nombre(m.con.get(i));
		}
		return nombres;
	}

	/** De más a menos puntos; si empatan, quien ha ganado más veces. */
	static List<Map.Entry<UUID, Integer>> clasificacion() {
		cambiarDeSemana();
		return orden(estado());
	}

	private static List<Map.Entry<UUID, Integer>> orden(Estado e) {
		List<Map.Entry<UUID, Integer>> l = new ArrayList<>(e.puntos.entrySet());
		l.sort((a, b) -> !a.getValue().equals(b.getValue()) ? b.getValue() - a.getValue() : e.victorias.getOrDefault(b.getKey(), 0) - e.victorias.getOrDefault(a.getKey(), 0));
		return l;
	}

	/** @param textura la de su aspecto y su firma, o null si no se conoce */
	static void ganaTorneo(UUID id, String textura, String firma) {
		Estado e = estado();
		e.torneo = id;
		e.torneoAspecto = textura;
		e.torneoFirma = firma;
		Parcelas.guardar();
	}

	/** La figura de quien ganó el último torneo, o null si todavía no lo ha ganado nadie. */
	static Recompensas.Primero figura() {
		Estado e = estado();
		return e.torneo == null ? null : new Recompensas.Primero(Parcelas.nombre(e.torneo), Recompensas.aspecto(e.torneoAspecto, e.torneoFirma));
	}

	static UUID campeon() {
		return estado().campeon;
	}

	static int victorias(UUID id) {
		return estado().victorias.getOrDefault(id, 0);
	}

	private static void cambiarDeSemana() {
		Estado e = estado();
		long ahora = Economia.semana();
		if (e.semana == ahora) {
			return;
		}
		var orden = orden(e);
		if (e.campeon != null) {
			String antes = e.antes;
			Parcelas.cambiar(e.campeon, c -> {
				c.titulos.remove(MAQUINA.clave());
				if (MAQUINA.clave().equals(c.titulo)) {
					c.titulo = antes;
				}
			});
		}
		e.campeon = orden.size() < MINIMO ? null : orden.getFirst().getKey();
		e.antes = null;
		e.avisado = false;
		e.puntos.clear();
		e.semana = ahora;
		if (e.campeon != null) {
			e.antes = Parcelas.cuenta(e.campeon).titulo;
			Parcelas.cambiar(e.campeon, c -> {
				c.titulos.add(MAQUINA.clave());
				c.titulo = MAQUINA.clave();
			});
			Parcelas.repartir(Map.of(e.campeon, PREMIO), "Juegos del Calvo");
			Discord.ivy("🏆 **" + Parcelas.nombre(e.campeon) + "** ha ganado la semana en los Juegos del Calvo");
		} else {
			Parcelas.guardar();
		}
	}

	/** Se vuelve a poner el título, si lo tiene. */
	static boolean titulo(UUID id) {
		if (!id.equals(campeon())) {
			return false;
		}
		Caprichos.Clase.TITULO.poner(id, MAQUINA);
		return true;
	}

	static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		cambiarDeSemana();
		Estado e = estado();
		ServerPlayer j = e.campeon == null || e.avisado ? null : servidor.getPlayerList().getPlayer(e.campeon);
		if (j != null && Sesion.iniciada(j) && !Bienvenida.ocupada(j)) {
			e.avisado = true;
			Parcelas.guardar();
			Notificaciones.aTodos(Notificaciones.Tipo.JUGADORES, Texto.destacado("evento", "&f&l" + Parcelas.nombre(e.campeon) + " &fganó la semana pasada en los Juegos del Calvo."), otro -> otro != j);
			j.sendSystemMessage(Texto.aviso("&aHas ganado la semana en los Juegos del Calvo: &e¤" + PREMIO + " &fy el título &dMáquina &fhasta el lunes."));
		}
	}
}
