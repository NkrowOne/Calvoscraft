package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Partida.Tipo;
import gg.calvos.craft.red.VotacionPayload;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/**
 * La votación del próximo juego: el servidor propone tres, cada jugador vota uno y se sortea entre todos los votos, así que el más votado tiene más posibilidades, pero no la partida asegurada.
 * Votar es apuntarse. Es un solo aviso pequeño y sin sonido: quien no lo amplía no vuelve a saber nada de esa partida; el sorteo y el comienzo los ven los que votan (decisión del dueño).
 * Cuándo se vota y lo que pasa después está en {@link Juegos}.
 */
final class Votacion {
	/** La tarjeta. Al votar, su nombre llega con el número de la opción detrás: «votacion:1». */
	static final String TARJETA = "votacion";
	private static final int OPCIONES = 3;
	/** Lo que dura; la de jugar otra, menos: están todos delante. Lo que queda cuando ya han votado todos, y lo mínimo para enseñársela a quien tenía otra petición por contestar. */
	private static final int DURA = 45 * 20, DURA_OTRA = 25 * 20, CORTA = 4 * 20, TARDE = 20 * 20;
	/** Los que tienen que estar conectados para proponer un juego, y los votos para que se juegue. */
	static final int MINIMO = 2;
	/** A quien acaba de llegar no se le pide nada. */
	private static final int LLEGA = 60 * 20;

	/** Los últimos juegos a los que se ha jugado, del más reciente al más antiguo. */
	private static final List<Tipo> ULTIMOS = new ArrayList<>();
	/** Cuándo se puede volver a proponer Los esbirros. */
	private static int esbirros;

	final List<Tipo> opciones;
	/** Los que acaban de jugar, si es para jugar otra; si no, null. */
	private final Set<UUID> jugaron;
	private final Map<UUID, Integer> votos = new LinkedHashMap<>();
	/** A los que ya se ha avisado, y los que han contestado algo. */
	private final Set<UUID> avisados = new HashSet<>(), contestan = new HashSet<>();
	/** Lo último que se ha enseñado a cada uno en su tarjeta. */
	private final Map<UUID, VotacionPayload> tarjetas = new HashMap<>();
	private List<Integer> papeletas = List.of();
	private int sale = -1;

	/** @param jugaron los que acaban de terminar una partida, o null si es para todos */
	Votacion(int hay, Set<UUID> jugaron) {
		this.opciones = proponer(hay);
		this.jugaron = jugaron;
	}

	// --- Qué se propone -------------------------------------------------------------------------------

	/** Los conectados con los que un juego tiene gracia: los que hacen falta para jugarlo y, en Brocha gorda, dos por equipo. El de la misión de la semana sale en cuanto se puede jugar. */
	static int desde(Tipo k) {
		return k == Tipo.BROCHA && !Semana.pide(k) ? 4 : Math.max(MINIMO, k.minimo());
	}

	/** Tres distintos, sin los dos últimos mientras haya otros. El que pide la misión de la semana, si no es de esos, va siempre. */
	private static List<Tipo> proponer(int hay) {
		List<Tipo> l = new ArrayList<>();
		for (Tipo k : Tipo.values()) {
			if (k.seVota() && desde(k) <= Math.max(MINIMO, hay) && (k != Tipo.ESBIRROS || Juegos.ahora() >= esbirros)) {
				l.add(k);
			}
		}
		Collections.shuffle(l, Azar.SORTEO);
		// Los que no son de los últimos, delante; de esos, antes el más antiguo.
		l.sort(Comparator.comparingInt(k -> ULTIMOS.contains(k) ? ULTIMOS.size() - ULTIMOS.indexOf(k) : Semana.pide(k) ? -1 : 0));
		l = new ArrayList<>(l.subList(0, Math.min(OPCIONES, l.size())));
		Collections.shuffle(l, Azar.SORTEO);
		return List.copyOf(l);
	}

	/** Se ha empezado a jugar a ese. @param descanso lo que tardan en volver a salir Los esbirros */
	static void anotar(Tipo cual, int descanso) {
		ULTIMOS.remove(cual);
		ULTIMOS.addFirst(cual);
		if (ULTIMOS.size() > 2) {
			ULTIMOS.removeLast();
		}
		if (cual == Tipo.ESBIRROS) {
			esbirros = Juegos.ahora() + descanso;
		}
	}

	// --- Los votos ------------------------------------------------------------------------------------

	int dura() {
		return this.otra() ? DURA_OTRA : DURA;
	}

	/** Si es para jugar otra al terminar una partida. */
	boolean otra() {
		return this.jugaron != null;
	}

	Integer voto(ServerPlayer j) {
		return this.votos.get(j.getUUID());
	}

	int votos(int cual) {
		return Collections.frequency(this.votos.values(), cual);
	}

	void votar(ServerPlayer j, int cual, int quedan) {
		this.votos.put(j.getUUID(), cual);
		this.contestan.add(j.getUUID());
		this.avisados.add(j.getUUID());
		this.mandar(j, quedan, true);
	}

	/** Ha dicho que no, o que ya no juega: su tarjeta se retira. */
	void dejar(ServerPlayer j) {
		this.votos.remove(j.getUUID());
		this.contestan.add(j.getUUID());
		this.avisados.add(j.getUUID());
		this.retirar(j);
	}

	/** Solo cuentan los de quienes siguen aquí. */
	void quedan(Collection<UUID> apuntados) {
		this.votos.keySet().retainAll(apuntados);
	}

	/** Lo que hace falta para que se juegue: dos votos y, para jugar otra, más de la mitad de los que han jugado. Sin nadie más conectado basta uno: es una prueba de un administrador. */
	int hacenFalta() {
		return this.otra() ? this.jugaron.size() / 2 + 1 : Math.min(MINIMO, Juegos.conectados().size());
	}

	boolean bastan() {
		return (this.otra() ? this.votos.keySet().stream().filter(this.jugaron::contains).count() : this.votos.size()) >= Math.max(1, this.hacenFalta());
	}

	/** Lo que queda, contando con que ya hayan contestado todos los que podían. */
	int acortar(int quedan) {
		boolean todos = this.otra() ? this.contestan.containsAll(this.jugaron) : Juegos.conectados().stream().allMatch(j -> this.contestan.contains(j.getUUID()));
		return todos && quedan > CORTA ? CORTA : quedan;
	}

	/**
	 * Saca un voto. Los de un juego para el que no hay bastantes apuntados no entran en la urna; si se queda vacía, van las demás opciones.
	 * @return el juego, o null si ninguno puede jugarse
	 */
	Tipo sortear() {
		int van = this.votos.size();
		List<Integer> urna = new ArrayList<>(this.votos.values().stream().filter(k -> this.opciones.get(k).minimo() <= van).toList());
		if (urna.isEmpty()) {
			IntStream.range(0, this.opciones.size()).filter(k -> this.opciones.get(k).minimo() <= van).forEach(urna::add);
		}
		if (urna.isEmpty()) {
			return null;
		}
		Collections.shuffle(urna, Azar.SORTEO);
		this.papeletas = List.copyOf(urna);
		this.sale = Azar.SORTEO.nextInt(urna.size());
		return this.opciones.get(urna.get(this.sale));
	}

	/** Lo que se ve el sorteo antes de dar paso a la tarjeta del juego. */
	int giro() {
		return VotacionPayload.dura(this.papeletas);
	}

	// --- Lo que se enseña -----------------------------------------------------------------------------

	/** Una vez por segundo. La primera vez avisa; después, solo pone al día la tarjeta de quien la tiene. @param reloj si ha cambiado lo que queda. @param calla si no se le debe avisar. @return si acaba de avisar */
	boolean ensenar(ServerPlayer j, int quedan, boolean reloj, boolean calla) {
		UUID id = j.getUUID();
		if (this.avisados.contains(id)) {
			VotacionPayload antes = this.tarjetas.get(id);
			if (antes != null && (reloj || !antes.equals(this.de(j, quedan, false).sinReloj()))) {
				this.mandar(j, quedan, false);
			}
			return false;
		}
		// Con otra petición por contestar o en combate, espera; si no le da tiempo, esta vez no se entera.
		if (calla || quedan < (this.otra() ? 0 : TARDE) || !this.otra() && j.tickCount < LLEGA || this.otra() && !this.jugaron.contains(id) || Juegos.juega(j) || Peticiones.pendiente(j) || Combate.enCombate(j)) {
			return false;
		}
		this.avisados.add(id);
		if (!this.mandar(j, quedan, true)) {
			this.escribir(j);
		}
		return true;
	}

	/** Sin tarjetas, una línea en el chat con un botón por juego. */
	private void escribir(ServerPlayer j) {
		int premio = this.premio(j);
		var linea = Texto.destacado("evento", (this.otra() ? "&f&l¿Otra partida? &fVota un juego. " : "&f&lJuegos del Calvo&f: vota el próximo juego. ") + (premio == 0 || this.otra() ? "" : "Gana hasta &e¤" + premio + "&f. "));
		for (Tipo k : this.opciones) {
			linea.append(Texto.boton("&a[" + k.nombre + "]", "/juegos votar " + k.clave(), "&f" + k.reglas() + "\n&7Al votar, participas")).append(" ");
		}
		j.sendSystemMessage(linea);
	}

	/** A quien lleva el modpack o juega en Bedrock, su tarjeta. @return si la tiene */
	private boolean mandar(ServerPlayer j, int quedan, boolean muestra) {
		if (!conTarjeta(j)) {
			return this.enBedrock(j, quedan);
		}
		VotacionPayload que = this.de(j, quedan, muestra);
		this.tarjetas.put(j.getUUID(), que.sinReloj());
		ServerPlayNetworking.send(j, que);
		return true;
	}

	private boolean enBedrock(ServerPlayer j, int quedan) {
		if (!AvisosBedrock.puede(j)) {
			return false;
		}
		if (this.sale >= 0) { // El sorteo lo ve en grande: ver pasa.
			this.retirar(j);
			return true;
		}
		this.tarjetas.put(j.getUUID(), this.de(j, quedan, false).sinReloj());
		Integer voto = this.voto(j);
		int premio = this.premio(j), van = this.votos.size();
		List<String> l = this.opciones.stream().map(k -> k.nombre).toList();
		String juegos = l.size() < 2 ? l.getFirst() : String.join(", ", l.subList(0, l.size() - 1)) + " o " + l.getLast();
		AvisosBedrock.poner(j, TARJETA, new AvisosBedrock.Carta(
			AvisosBedrock.AZUL, AvisosBedrock.figura(voto == null ? "juegos" : "juego_" + this.opciones.get(voto).clave()), "Juegos del Calvo",
			voto != null ? "Tu voto: " + this.opciones.get(voto).nombre : this.otra() ? "¿Otra partida?" : "Vota el próximo juego",
			voto != null ? "Se sortea entre todos los votos. " + (van == 1 ? "De momento, solo el tuyo." : "Ya habéis votado " + van + ".") : juegos + "." + (premio == 0 ? "" : " Gana hasta ¤" + premio + "."),
			"", voto != null ? "Agáchate y abre el inventario para cambiarlo." : AvisosBedrock.RESPONDER, Math.max(1, quedan), this.dura(), this::abrir
		));
		return true;
	}

	/** En Bedrock, para votar con el dedo. Quien ya ha votado puede cambiarlo o dejarlo en el menú de los juegos. */
	private void abrir(ServerPlayer j) {
		if (Juegos.votacion() != this || this.voto(j) != null) {
			MenuJuegos.abrir(j);
			return;
		}
		List<Formularios.Boton> l = new ArrayList<>();
		for (int i = 0; i < this.opciones.size(); i++) {
			Tipo k = this.opciones.get(i);
			String cual = TARJETA + ":" + i;
			l.add(new Formularios.Boton("§f" + k.nombre + "\n§r" + k.breve(), AvisosBedrock.figura("juego_" + k.clave()), () -> Juegos.contestar(j, cual, true)));
		}
		l.add(new Formularios.Boton("§fAhora no", "ui/cancel", () -> Juegos.contestar(j, TARJETA, false)));
		l.add(AvisosBedrock.perfil(j));
		int premio = this.premio(j);
		Formularios.lista(j, Texto.de("Juegos del Calvo"), Formularios.texto(j, Texto.de(
			(this.otra() ? "&f¿Otra partida? Vota un juego." : "&fVota el próximo juego y participas.") + " Se sortea entre todos los votos." + (premio == 0 ? "" : " Gana hasta &e¤" + premio + "&f.") + (Viajes.estaEnCasa(j) ? "" : "\n&7Se juega en la ciudad: al votar, viajas allí.")
		)), l, () -> true, () -> {
		});
	}

	private VotacionPayload de(ServerPlayer j, int quedan, boolean muestra) {
		List<VotacionPayload.Opcion> l = new ArrayList<>();
		for (int i = 0; i < this.opciones.size(); i++) {
			Tipo k = this.opciones.get(i);
			int cual = i;
			l.add(new VotacionPayload.Opcion(k.clave(), k.nombre, k.breve(), this.votos.entrySet().stream().filter(e -> e.getValue() == cual).map(Map.Entry::getKey).toList()));
		}
		return new VotacionPayload(
			muestra, this.otra(), !Viajes.estaEnCasa(j), this.hacenFalta(), this.premio(j), Math.max(1, quedan), this.dura(), this.votos.getOrDefault(j.getUUID(), -1), l, this.papeletas, this.sale
		);
	}

	private int premio(ServerPlayer j) {
		return this.opciones.stream().mapToInt(k -> Juegos.hasta(j, k)).max().orElse(0);
	}

	/** Con el modpack. En Bedrock también sale en una tarjeta, pero el sorteo y el juego elegido van en grande. */
	static boolean conTarjeta(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, VotacionPayload.TYPE);
	}

	/** Le ha llegado la invitación de un amigo: una tarjeta basta. La suya vuelve cuando vote. */
	void apartar(ServerPlayer j) {
		this.avisados.add(j.getUUID());
		this.retirar(j);
	}

	private void retirar(ServerPlayer j) {
		if (this.tarjetas.remove(j.getUUID()) != null) {
			if (conTarjeta(j)) {
				ServerPlayNetworking.send(j, VotacionPayload.retirar());
			} else {
				AvisosBedrock.quitar(j, TARJETA);
			}
		}
	}

	/** Se acabó de votar: el sorteo, a los que juegan; a los demás se les retira la tarjeta. @param quedan lo que falta para empezar */
	void cerrar(List<ServerPlayer> hay, Set<UUID> juegan, int quedan) {
		for (ServerPlayer j : hay) {
			if (!juegan.contains(j.getUUID())) {
				this.retirar(j);
			} else if (this.sale >= 0) {
				this.mandar(j, quedan, true);
			}
		}
	}

	/** Los que han tenido la tarjeta delante y no han contestado. Una línea del chat se pierde sin querer: quien solo ha recibido eso no cuenta. */
	List<UUID> callan() {
		return this.tarjetas.keySet().stream().filter(id -> !this.contestan.contains(id)).toList();
	}

	/** El nombre que se ve pasar en ese instante del sorteo sin el modpack: cada vez más despacio, hasta el elegido. Null si no toca cambiar. */
	String pasa(int t) {
		int gira = this.giro() - VotacionPayload.LEE;
		int vuelta = vuelta(t, gira);
		return t >= gira || t > 0 && vuelta == vuelta(t - 1, gira) ? null : this.opciones.get(this.papeletas.get(Math.floorMod(this.sale - (VUELTAS - vuelta), this.papeletas.size()))).nombre;
	}

	private static final int VUELTAS = 16;

	private static int vuelta(int t, int gira) {
		double k = 1 - Math.min(1, t / (double) Math.max(1, gira));
		return (int) Math.round(VUELTAS * (1 - k * k * k));
	}
}
