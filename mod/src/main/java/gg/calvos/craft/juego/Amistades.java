package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.PeticionPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Quién es amigo de quién. La amistad se pide y el otro la acepta: desde ese momento lo son los dos. Es la misma lista en el juego y en el launcher,
 * y no da permiso para construir: de eso se ocupa {@link Permisos}.
 *
 * Siempre en el hilo del servidor. Cualquiera de los dos puede estar desconectado, y da igual con cuál de sus cuentas unidas se pregunte por alguien.
 */
final class Amistades {
	enum Accion {
		PEDIR, ACEPTAR, RECHAZAR, CANCELAR, QUITAR
	}

	enum Resultado {
		HECHO,
		/** Los dos la habían pedido: ya son amigos. */
		ACEPTADA,
		YA_AMIGOS, YA_PEDIDA,
		/** Esa cuenta no ha entrado nunca en el servidor. */
		NO_ESTA,
		/** La solicitud se ha cancelado o ha caducado, o no eran amigos. */
		NO_HAY,
		/** Uno de los dos no puede tener más amigos. */
		LLENA,
		/** Demasiadas solicitudes seguidas, o demasiadas sin contestar. */
		ESPERA,
		TU_MISMO;

		boolean bien() {
			return this == HECHO || this == ACEPTADA;
		}
	}

	static final int AMIGOS = 100;
	/** Las que puede tener alguien sin contestar, enviadas y recibidas, y las que puede enviar en {@link #RATO}. */
	private static final int ENVIADAS = 20, RECIBIDAS = 50, SEGUIDAS = 10;
	private static final long MINUTO = 60_000L, RATO = 10 * MINUTO, CADUCA = 30 * 24 * 60 * MINUTO;
	/** Cancelar una solicitud y volver a enviarla no repite el aviso hasta pasado este tiempo. */
	private static final long REPETIR = 60 * MINUTO;
	private static final int TARJETA = 60 * 20;
	private static final Map<UUID, Deque<Long>> ULTIMAS = new HashMap<>();
	private static final Map<String, Long> AVISADOS = new HashMap<>();
	/** Recién arrancado, el servidor recibe a todos a la vez: no se dice quién se conecta. Lo que se ve el aviso, en tics los dos. */
	private static final int ARRANQUE = 3 * 60 * 20, AVISO = 4 * 20;
	/** Quien sale y vuelve a entrar en este tiempo no se ha ido: ha reiniciado el juego o ha perdido la conexión. */
	private static final long AUSENCIA = 30 * MINUTO;
	/** Lo que se espera por si llega otro a la vez, y lo que pasa como poco entre dos avisos: quien llega en ese rato sale en el siguiente. */
	private static final long JUNTOS = 5_000, PAUSA = 5 * MINUTO;
	/** Las letras de dos nombres, con su «y», que caben en la tarjeta. Si no, se dice cuántos son. */
	private static final int CABEN = 17;

	private static final class Llegadas {
		final Set<UUID> quienes = new LinkedHashSet<>();
		/** Cuándo se puede avisar. */
		long toca;

		void apuntar(UUID quien, long t) {
			if (this.quienes.isEmpty()) {
				this.toca = Math.max(this.toca, t + JUNTOS);
			}
			this.quienes.add(quien);
		}
	}

	/** De quién se le tiene que avisar a cada uno. */
	private static final Map<UUID, Llegadas> LLEGADAS = new HashMap<>();
	private static final Map<UUID, Long> SALIERON = new HashMap<>();

	private Amistades() {
	}

	private static long ahora() {
		return System.currentTimeMillis();
	}

	// ---- Consultar ----

	static Set<UUID> amigos(UUID yo) {
		return Set.copyOf(cuenta(yo).amistades);
	}

	static boolean son(UUID uno, UUID otro) {
		return cuenta(uno).amistades.contains(Cuentas.titular(otro));
	}

	/** De quién tiene solicitudes por contestar, de la más nueva a la más antigua. */
	static Set<UUID> recibidas(UUID yo) {
		UUID quien = Cuentas.titular(yo);
		return vivas(cuenta(yo).solicitudes).filter(de -> !Nombres.ignora(quien, de)).collect(Collectors.toCollection(LinkedHashSet::new));
	}

	/** A quién se la ha enviado y no ha contestado. También salen las rechazadas, hasta que caducan: no se le dice que lo han rechazado. */
	static Set<UUID> enviadas(UUID yo) {
		return vivas(cuenta(yo).pedidas).collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private static Parcelas.Cuenta cuenta(UUID id) {
		return Parcelas.cuenta(Cuentas.titular(id));
	}

	private static Stream<UUID> vivas(Map<UUID, Long> l) {
		return l.entrySet().stream().filter(e -> viva(e.getValue())).sorted(Map.Entry.<UUID, Long>comparingByValue().reversed()).map(Map.Entry::getKey);
	}

	private static boolean viva(Long cuando) {
		return cuando != null && ahora() - cuando < CADUCA;
	}

	/** Si {@code yo}, conectado o no, puede saber que el otro está en línea: un administrador oculto consta como desconectado. */
	static boolean enLinea(UUID yo, UUID otro) {
		ServerPlayer q = conectado(otro), j = conectado(yo);
		return q != null && Sesion.iniciada(q) && (j != null ? q.broadcastToPlayer(j) : !Visible.oculto(q));
	}

	static ServerPlayer conectado(UUID id) {
		return CalvosCraft.servidor().getPlayerList().getPlayer(Cuentas.titular(id));
	}

	/** Sus amigos, para una lista en la que van los primeros: antes los que están en línea y, entre ellos, por nombre. */
	static List<UUID> ordenados(UUID yo) {
		Map<UUID, Boolean> estan = amigos(yo).stream().collect(Collectors.toMap(id -> id, id -> enLinea(yo, id)));
		return estan.keySet().stream().sorted(Comparator.comparing((UUID id) -> !estan.get(id)).thenComparing(Parcelas::nombre, String.CASE_INSENSITIVE_ORDER)).toList();
	}

	// ---- Cambiar ----

	static Resultado hacer(Accion que, UUID yo, UUID otro) {
		return switch (que) {
			case PEDIR -> pedir(yo, otro);
			case ACEPTAR -> aceptar(yo, otro);
			case RECHAZAR -> rechazar(yo, otro);
			case CANCELAR -> cancelar(yo, otro);
			case QUITAR -> quitar(yo, otro);
		};
	}

	/** A quien la rechazó antes, o ignora a quien la envía, no le llega; quien la envía recibe la misma respuesta que con cualquier otro. */
	static Resultado pedir(UUID de, UUID a) {
		UUID yo = Cuentas.titular(de), otro = Cuentas.titular(a);
		if (yo.equals(otro)) {
			return Resultado.TU_MISMO;
		}
		if (Parcelas.perfil(otro).isEmpty()) {
			return Resultado.NO_ESTA;
		}
		Parcelas.Cuenta mia = Parcelas.cuenta(yo), suya = Parcelas.cuenta(otro);
		if (mia.amistades.contains(otro)) {
			return Resultado.YA_AMIGOS;
		}
		if (viva(suya.pedidas.get(yo))) { // También si se la rechazó y ha cambiado de idea.
			return unir(yo, otro) ? Resultado.ACEPTADA : Resultado.LLENA;
		}
		if (viva(mia.pedidas.get(otro))) {
			return Resultado.YA_PEDIDA;
		}
		if (mia.amistades.size() >= AMIGOS) {
			return Resultado.LLENA;
		}
		if (enviadas(yo).size() >= ENVIADAS || vivas(suya.solicitudes).count() >= RECIBIDAS || seguidas(yo)) {
			return Resultado.ESPERA;
		}
		boolean llega = !viva(suya.rechazadas.get(yo)) && !Nombres.ignora(otro, yo);
		long t = ahora();
		Parcelas.cambiarVarios(c -> {
			limpiar(c.apply(yo));
			c.apply(yo).pedidas.put(otro, t);
			if (llega) {
				limpiar(c.apply(otro));
				c.apply(otro).solicitudes.put(yo, t);
			}
		});
		if (llega && avisable(yo, otro)) {
			avisar(yo, otro);
		}
		return Resultado.HECHO;
	}

	static Resultado aceptar(UUID yo, UUID de) {
		UUID quien = Cuentas.titular(yo), otro = Cuentas.titular(de);
		if (son(quien, otro)) {
			return Resultado.YA_AMIGOS;
		}
		if (!viva(Parcelas.cuenta(quien).solicitudes.get(otro))) {
			return Resultado.NO_HAY;
		}
		return unir(quien, otro) ? Resultado.HECHO : Resultado.LLENA;
	}

	static Resultado rechazar(UUID yo, UUID de) {
		UUID quien = Cuentas.titular(yo), otro = Cuentas.titular(de);
		if (!viva(Parcelas.cuenta(quien).solicitudes.get(otro))) {
			return Resultado.NO_HAY;
		}
		Parcelas.cambiar(quien, c -> {
			c.solicitudes.remove(otro);
			c.rechazadas.put(otro, ahora());
		});
		retirar(quien, otro);
		return Resultado.HECHO;
	}

	static Resultado cancelar(UUID yo, UUID para) {
		UUID quien = Cuentas.titular(yo), otro = Cuentas.titular(para);
		if (!viva(Parcelas.cuenta(quien).pedidas.get(otro))) {
			return Resultado.NO_HAY;
		}
		Parcelas.cambiarVarios(c -> {
			c.apply(quien).pedidas.remove(otro);
			c.apply(otro).solicitudes.remove(quien);
		});
		retirar(otro, quien);
		return Resultado.HECHO;
	}

	/** Deja de serlo para los dos. Los permisos para construir no cambian. */
	static Resultado quitar(UUID yo, UUID otro) {
		UUID uno = Cuentas.titular(yo), dos = Cuentas.titular(otro);
		if (!son(uno, dos)) {
			return Resultado.NO_HAY;
		}
		Parcelas.cambiarVarios(c -> {
			separar(c.apply(uno), dos);
			separar(c.apply(dos), uno);
		});
		return Resultado.HECHO;
	}

	private static void separar(Parcelas.Cuenta c, UUID de) {
		c.amistades.remove(de);
		c.escondidos.remove(de);
	}

	/** @return false si a alguno no le caben más */
	private static boolean unir(UUID yo, UUID otro) {
		if (Parcelas.cuenta(yo).amistades.size() >= AMIGOS || Parcelas.cuenta(otro).amistades.size() >= AMIGOS) {
			return false;
		}
		Parcelas.cambiarVarios(c -> {
			juntar(c.apply(yo), otro);
			juntar(c.apply(otro), yo);
		});
		retirar(yo, otro);
		retirar(otro, yo);
		String nombre = Parcelas.nombre(yo);
		ServerPlayer q = conectado(otro);
		if (q == null) {
			Buzon.dejar(otro, "amigos", nombre + " ha aceptado tu solicitud", "Ya sois amigos", "/perfil amigos");
		} else {
			Notificaciones.decir(q, Notificaciones.Tipo.AMIGOS, Texto.aviso("&a" + nombre + " ha aceptado tu solicitud de amistad." + (Amigos.conMapa(q) ? " &fYa os veis en el mapa." : "")));
			Amigos.decir(q, nombre + " ha aceptado tu solicitud. Ya os veis en el mapa."); // Con el mapa abierto no se lee el chat.
		}
		return true;
	}

	private static void juntar(Parcelas.Cuenta c, UUID con) {
		c.amistades.add(con);
		contestada(c, con);
	}

	private static void contestada(Parcelas.Cuenta c, UUID con) {
		c.solicitudes.remove(con);
		c.pedidas.remove(con);
		c.rechazadas.remove(con);
	}

	/** Al unir la cuenta de Bedrock con la de Java, sus amigos y sus solicitudes pasan a la que se va a usar; en las listas de los demás, también. */
	static void trasladar(UUID bedrock, UUID java) {
		Parcelas.cambiarVarios(c -> {
			Parcelas.Cuenta deja = c.apply(bedrock), usa = c.apply(java);
			for (UUID id : Parcelas.cuentas()) {
				if (!id.equals(java) && !id.equals(bedrock)) {
					cambiar(c.apply(id), bedrock, java);
				}
			}
			usa.amistades.addAll(deja.amistades);
			usa.escondidos.addAll(deja.escondidos);
			deja.solicitudes.forEach((id, t) -> usa.solicitudes.merge(id, t, Math::max));
			deja.pedidas.forEach((id, t) -> usa.pedidas.merge(id, t, Math::max));
			deja.rechazadas.forEach((id, t) -> usa.rechazadas.merge(id, t, Math::max));
			for (UUID yo : List.of(bedrock, java)) { // Entre las dos ya no hay nada que pedir.
				separar(usa, yo);
				contestada(usa, yo);
			}
			usa.amistades.forEach(id -> contestada(usa, id));
			deja.amistades.clear();
			deja.escondidos.clear();
			deja.solicitudes.clear();
			deja.pedidas.clear();
			deja.rechazadas.clear();
		});
	}

	private static void cambiar(Parcelas.Cuenta c, UUID antes, UUID ahora) {
		if (c.amistades.remove(antes)) {
			c.amistades.add(ahora);
		}
		if (c.escondidos.remove(antes)) {
			c.escondidos.add(ahora);
		}
		for (Map<UUID, Long> l : List.of(c.solicitudes, c.pedidas, c.rechazadas)) {
			Long t = l.remove(antes);
			if (t != null) {
				l.merge(ahora, t, Math::max);
			}
		}
		if (c.amistades.contains(ahora)) {
			contestada(c, ahora);
		}
	}

	private static void limpiar(Parcelas.Cuenta c) {
		c.solicitudes.values().removeIf(t -> !viva(t));
		c.pedidas.values().removeIf(t -> !viva(t));
		c.rechazadas.values().removeIf(t -> !viva(t));
	}

	/** Si ha enviado demasiadas en poco tiempo; si no, apunta esta. */
	private static boolean seguidas(UUID yo) {
		long t = ahora();
		ULTIMAS.values().removeIf(l -> t - l.peekLast() > RATO);
		Deque<Long> l = ULTIMAS.computeIfAbsent(yo, k -> new ArrayDeque<>());
		while (!l.isEmpty() && t - l.peekFirst() > RATO) {
			l.removeFirst();
		}
		if (l.size() >= SEGUIDAS) {
			return true;
		}
		l.addLast(t);
		return false;
	}

	// ---- Al conectarse ----

	/** Queda apuntado cuándo se va y con qué skin, si ha llegado a iniciar sesión. De un administrador oculto no se apunta la hora: nadie sabía que estaba. */
	static void sale(ServerPlayer j) {
		SALIERON.put(j.getUUID(), ahora() + AUSENCIA);
		if (Sesion.iniciada(j)) {
			Pieles.Piel piel = Pieles.puesta(j);
			boolean oculto = Visible.oculto(j);
			Parcelas.cambiar(j.getUUID(), c -> {
				c.piel = piel.textura();
				c.pielFina = piel.fina();
				c.visto = oculto ? c.visto : ahora();
			});
		}
	}

	/** Hace cuánto salió del servidor, o null si no se sabe: «hace 3 horas». */
	static String visto(UUID id) {
		long t = Parcelas.cuenta(id).visto, minutos = Math.max(0, ahora() - t) / MINUTO, horas = minutos / 60, dias = horas / 24;
		return t == 0 ? null : minutos < 1 ? "hace un momento" : horas < 1 ? hace(minutos, "minuto") : dias < 1 ? hace(horas, "hora") : dias < 60 ? hace(dias, "día") : dias < 365 ? "hace " + dias / 30 + " meses" : "hace más de un año";
	}

	private static String hace(long n, String que) {
		return "hace " + n + " " + que + (n == 1 ? "" : "s");
	}

	static void registrar() {
		ServerTickEvents.END_SERVER_TICK.register(servidor -> {
			if (servidor.getTickCount() % 20 == 0) {
				contar();
			}
		});
	}

	/** Acaba de entrar: se les cuenta a sus amigos en línea. */
	static void llega(ServerPlayer j) {
		long t = ahora();
		SALIERON.values().removeIf(hasta -> hasta <= t);
		UUID yo = j.getUUID();
		if (SALIERON.containsKey(yo) || CalvosCraft.servidor().getTickCount() < ARRANQUE) {
			return;
		}
		for (UUID id : amigos(yo)) {
			ServerPlayer q = conectado(id);
			if (q != null && atiende(q)) {
				LLEGADAS.computeIfAbsent(q.getUUID(), k -> new Llegadas()).apuntar(yo, t);
			}
		}
	}

	/** Si se le puede contar ahora: ni en una partida, ni en un combate, ni con los avisos de amigos silenciados. */
	private static boolean atiende(ServerPlayer q) {
		return Sesion.iniciada(q) && !Juegos.juega(q) && !Combate.enCombate(q) && Notificaciones.quiere(q, Notificaciones.Tipo.AMIGOS);
	}

	/** Cada segundo: cuenta juntos, en un solo aviso, a los que han ido llegando. */
	private static void contar() {
		long t = ahora();
		LLEGADAS.entrySet().removeIf(e -> {
			Llegadas l = e.getValue();
			if (l.quienes.isEmpty() || t < l.toca) {
				return l.quienes.isEmpty() && t >= l.toca;
			}
			ServerPlayer q = CalvosCraft.servidor().getPlayerList().getPlayer(e.getKey());
			if (q == null) {
				return true;
			}
			List<ServerPlayer> estan = l.quienes.stream().filter(id -> enLinea(q.getUUID(), id)).map(Amistades::conectado).toList();
			l.quienes.clear();
			if (!estan.isEmpty() && atiende(q)) {
				l.toca = t + PAUSA;
				contar(q, estan);
			}
			return false;
		});
	}

	private static void contar(ServerPlayer q, List<ServerPlayer> estan) {
		String nombres = estan.stream().map(j -> j.getGameProfile().name()).collect(Collectors.joining(" y ")), hacen = estan.size() == 1 ? "se ha conectado" : "se han conectado";
		boolean caben = estan.size() == 1 || estan.size() == 2 && nombres.length() <= CABEN;
		String quienes = caben ? nombres : estan.size() + " amigos";
		if (!Peticiones.avisar(q, new AvisoPayload(AvisoPayload.AMIGO + (caben ? estan.getFirst().getUUID() : ""), "amigos", "Amigos", quienes, "", hacen, AVISO))) {
			q.sendSystemMessage(Texto.de("&a" + quienes + " &f" + hacen), true);
		}
	}

	// ---- Avisar ----

	private static boolean avisable(UUID yo, UUID otro) {
		long t = ahora();
		AVISADOS.values().removeIf(hasta -> hasta <= t);
		return AVISADOS.putIfAbsent(yo + " " + otro, t + REPETIR) == null;
	}

	/** Quien no está en línea la encuentra al entrar entre lo pendiente (ver Perfil.pendientes) y, si quiere, en Discord. */
	private static void avisar(UUID yo, UUID otro) {
		String nombre = Parcelas.nombre(yo);
		ServerPlayer q = conectado(otro);
		if (q == null) {
			Vinculos.buzon(otro, nombre + " te ha enviado una solicitud de amistad", "Responde en el juego con /amigos o desde el launcher");
			return;
		}
		boolean tarjeta = Sesion.iniciada(q) && Peticiones.mostrar(
			q, new PeticionPayload(tarjeta(yo), "", yo, "Amigos", nombre, "Te ha enviado una solicitud de amistad.", "Aceptar", "Rechazar", TARJETA, TARJETA), "amigos aceptar " + yo, "amigos rechazar " + yo
		);
		if (!tarjeta) {
			q.sendSystemMessage(Texto.aviso("&a" + nombre + " te ha enviado una solicitud de amistad. ")
				.append(Texto.boton("&a[Aceptar]", "/amigos aceptar " + yo, "&7Seréis amigos")).append(" ").append(Texto.boton("&c[Rechazar]", "/amigos rechazar " + yo, "&7No recibirá ningún aviso")));
		}
	}

	private static String tarjeta(UUID de) {
		return "amistad:" + de;
	}

	/** Ya está contestada, o se ha cancelado. */
	private static void retirar(UUID de, UUID quien) {
		ServerPlayer j = conectado(de);
		if (j != null) {
			Peticiones.quitar(j, tarjeta(quien));
		}
	}

	/** Lo que se le dice a quien lo ha hecho, en el juego o en el launcher. */
	static String texto(Accion que, Resultado r, String nombre) {
		return switch (r) {
			case HECHO -> switch (que) {
				case PEDIR -> "Solicitud de amistad enviada a " + nombre + ".";
				case ACEPTAR -> nombre + " y tú ya sois amigos.";
				case RECHAZAR -> "Has rechazado la solicitud de " + nombre + ".";
				case CANCELAR -> "Has cancelado la solicitud a " + nombre + ".";
				case QUITAR -> nombre + " ya no está entre tus amigos.";
			};
			case ACEPTADA -> nombre + " también te había enviado una solicitud. Ya sois amigos.";
			case YA_AMIGOS -> nombre + " ya está entre tus amigos.";
			case YA_PEDIDA -> "Ya has enviado una solicitud a " + nombre + ". Falta su respuesta.";
			case NO_ESTA -> "Ese jugador no ha entrado nunca en CalvosCraft.";
			case NO_HAY -> que == Accion.QUITAR ? nombre + " no está entre tus amigos." : "Esa solicitud ya no está disponible.";
			case LLENA -> "No se puede añadir: el máximo es de " + AMIGOS + " amigos por jugador.";
			case ESPERA -> "Ahora no puedes enviar más solicitudes. Cancela alguna pendiente o inténtalo más tarde.";
			case TU_MISMO -> "Esa es tu cuenta. Elige a otro jugador.";
		};
	}

	// ---- La lista de antes ----

	/**
	 * Hasta la actualización que estrena las solicitudes, añadir a alguien era a la vez amistad y permiso para construir. Los permisos se conservan todos, sin tocarlos.
	 * Quienes se habían añadido el uno al otro ya son amigos. Si solo lo hizo uno, queda como una solicitud suya; el otro no la recibe si entonces prefirió no añadirlo.
	 */
	static void repartir() {
		if (!Parcelas.porRepartir()) {
			return;
		}
		Map<UUID, Set<UUID>> anadidos = new HashMap<>();
		for (UUID dueno : Parcelas.conPermisos()) {
			Set<UUID> suyos = anadidos.computeIfAbsent(Cuentas.titular(dueno), k -> new HashSet<>());
			Parcelas.permitidos(dueno).stream().map(Cuentas::titular).filter(id -> !id.equals(Cuentas.titular(dueno))).forEach(suyos::add);
		}
		long t = ahora();
		int[] cuantas = new int[2];
		Parcelas.cambiarVarios(c -> {
			anadidos.forEach((uno, suyos) -> suyos.forEach(otro -> {
				if (anadidos.getOrDefault(otro, Set.of()).contains(uno)) {
					c.apply(uno).amistades.add(otro);
					cuantas[0]++;
				} else {
					c.apply(uno).pedidas.put(otro, t);
					(c.apply(otro).descartados.contains(uno) ? c.apply(otro).rechazadas : c.apply(otro).solicitudes).put(uno, t);
					cuantas[1]++;
				}
			}));
			Parcelas.repartida();
		});
		Parcelas.unidas().forEach((bedrock, java) -> trasladar(bedrock, java.id())); // Lo que las cuentas unidas antes tuvieran aparte, como a quién se le oculta el sitio.
		CalvosCraft.LOG.info("Amigos y permisos, en dos listas: {} amistades y {} solicitudes. Los permisos para construir no cambian", cuantas[0] / 2, cuantas[1]);
	}
}
