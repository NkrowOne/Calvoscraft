package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.ParticipantesPayload;
import gg.calvos.craft.red.PeticionPayload;
import gg.calvos.craft.red.RecordatorioPayload;
import gg.calvos.craft.red.RespuestaPayload;
import gg.calvos.craft.red.RotuloPayload;
import gg.calvos.craft.red.VotacionPayload;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * Todo lo que alguien puede aceptar o rechazar: unirse a los juegos, un teletransporte, un grupo de voz.
 * Con el modpack es una tarjeta en una esquina que se contesta con una tecla (cliente/Tarjetas); en Bedrock, otra igual que se contesta agachándose y abriendo el inventario ({@link AvisosBedrock}).
 * Las de los juegos y del concurso son para todos y no deben molestar: salen pequeñas y se amplían con la tecla.
 * Sin el modpack, {@link #mostrar} devuelve false y quien llama manda sus botones al chat.
 * Lo que solo informa, como un lugar descubierto, va con {@link #avisar}: una tarjeta dorada y sin teclas, que se apila con las demás y se retira sola.
 */
public final class Peticiones {
	/** Cada cuánto se retiran las caducadas, en tics. */
	private static final int REPASO = 20;
	private static final int VOZ = 60 * 20;
	/** Las letras que caben en la cabecera de la tarjeta de Bedrock. */
	private static final int CABECERA = 32;
	private static final String GRUPO = "voz:", VIAJE = "viaje:";
	/** La de quien espera a alguien que está a punto de teletransportarse, y cómo va: lo lee cliente/Tarjetas en el sitio de la figura, que esta no usa porque lleva una cara. */
	private static final String IDA = "ida:";
	static final String VA = "va", LLEGA = "llega", CANCELADO = "cancelado";
	private static final int OTRA = 20 * 20;

	/**
	 * @param acepta la orden que se ejecuta como el jugador; vacía, ninguna
	 * @param viaje si ya se le ha dicho que antes hay que ir a la ciudad: aceptar otra vez lo lleva
	 */
	private record Peticion(PeticionPayload que, String acepta, String rechaza, int hasta, boolean viaje) {
		int quedan() {
			return this.hasta - ahora();
		}
	}

	private static final Map<UUID, Map<String, Peticion>> PENDIENTES = new HashMap<>();

	private Peticiones() {
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PeticionPayload.TYPE, PeticionPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ParticipantesPayload.TYPE, ParticipantesPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(VotacionPayload.TYPE, VotacionPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RotuloPayload.TYPE, RotuloPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RecordatorioPayload.TYPE, RecordatorioPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AvisoPayload.TYPE, AvisoPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RespuestaPayload.TYPE, RespuestaPayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RespuestaPayload.TYPE, (r, ctx) -> ctx.server().execute(() -> contestar(ctx.player(), r.id(), r.acepta())));
		ServerPlayConnectionEvents.DISCONNECT.register((conexion, servidor) -> servidor.execute(() -> { // Llega por el hilo de la red.
			UUID id = conexion.getPlayer().getUUID();
			PENDIENTES.remove(id);
			servidor.getPlayerList().getPlayers().forEach(j -> {
				quitar(j, viaje(id));
				quitar(j, IDA + id);
			});
		}));
		ServerTickEvents.END_SERVER_TICK.register(Peticiones::tic);
		AvisosBedrock.registrar();
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static String viaje(UUID quien) {
		return VIAJE + quien;
	}

	/** @return si ya no hace falta decirlo en el chat */
	static boolean mostrar(ServerPlayer j, PeticionPayload que, String acepta, String rechaza) {
		return mostrar(j, que, acepta, rechaza, false);
	}

	/** De qué tipo de avisos es; null si no se puede silenciar, como la de quien ya se ha apuntado. */
	private static Notificaciones.Tipo tipo(String id) {
		return switch (id.split(":", 2)[0]) {
			case "viaje", "ida", "voz", "amistad", "partida", "sitio" -> Notificaciones.Tipo.AMIGOS;
			case Concurso.TARJETA, Juegos.INVITACION -> Notificaciones.Tipo.EVENTOS;
			case Recorrido.TARJETA -> Notificaciones.Tipo.ENTRADA;
			default -> null;
		};
	}

	/** @param viaje si la tarjeta ya dice que hay que ir a la ciudad */
	static boolean mostrar(ServerPlayer j, PeticionPayload que, String acepta, String rechaza, boolean viaje) {
		Notificaciones.Tipo tipo = tipo(que.id());
		if (tipo != null && !Notificaciones.quiere(j, tipo)) {
			return false; // Ni tarjeta ni formulario: la línea del chat, con sus botones.
		}
		boolean tarjeta = ServerPlayNetworking.canSend(j, PeticionPayload.TYPE);
		if (tarjeta && Modpack.de(j) != Modpack.Estado.AL_DIA) { // Un modpack anterior no tiene el dibujo de la moneda.
			que = new PeticionPayload(que.id(), que.figura(), que.cara(), que.apartado(), que.titulo(), que.detalle().replaceAll("¤(\\d+)", "$1 monedas"), que.aceptar(), que.rechazar(), que.quedan(), que.total());
		}
		if (!tarjeta && !AvisosBedrock.puede(j)) {
			return false;
		}
		Map<String, Peticion> suyas = PENDIENTES.computeIfAbsent(j.getUUID(), k -> new LinkedHashMap<>());
		suyas.remove(que.id()); // La que se repite pasa al final, con todo su tiempo.
		suyas.put(que.id(), new Peticion(que, acepta, rechaza, ahora() + que.quedan(), viaje));
		if (!que.id().equals(Juegos.APUNTADO)) { // Esa se pone al día cada segundo: se queda en su sitio y no tapa a las que llegan.
			AvisosBedrock.quitar(j, que.id());
		}
		mandar(j, que);
		if (!tarjeta && tipo == Notificaciones.Tipo.AMIGOS && !que.id().startsWith(IDA)) {
			Misiones.sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.4F, 1.4F); // En un móvil la tarjeta es pequeña, y quien la envía está esperando.
		}
		return true;
	}

	/** Una tarjeta que informa de algo y se retira sola. @return si la ha visto; si no (juega sin el modpack), quien llama lo dice de otra manera */
	static boolean avisar(ServerPlayer j, AvisoPayload que) {
		if (AvisosBedrock.puede(j)) {
			return AvisosBedrock.avisar(j, que);
		}
		if (!ServerPlayNetworking.canSend(j, AvisoPayload.TYPE)) {
			return false;
		}
		ServerPlayNetworking.send(j, que);
		return true;
	}

	/** Esta petición ha caducado, o se ha contestado de otra manera. */
	static void quitar(ServerPlayer j, String id) {
		Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID());
		if (suyas != null && suyas.remove(id) != null) {
			mandar(j, PeticionPayload.retirar(id));
		}
	}

	/** Lo mismo, aunque sea de las que no se contestan. */
	private static void retirar(ServerPlayer j, String id) {
		quitar(j, id);
		mandar(j, PeticionPayload.retirar(id));
	}

	/** Todas las de una clase, que empiezan igual y llevan detrás de quién son. */
	static void quitarTodas(ServerPlayer j, String empieza) {
		List.copyOf(PENDIENTES.getOrDefault(j.getUUID(), Map.of()).keySet()).stream().filter(id -> id.startsWith(empieza)).forEach(id -> quitar(j, id));
	}

	/** Si ve las tarjetas: lleva el modpack o juega en Bedrock. */
	static boolean conTarjetas(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, PeticionPayload.TYPE) || AvisosBedrock.puede(j);
	}

	/** Cambia lo que dice la cabecera a quien la tenga pendiente; el tiempo sigue. */
	static void titular(String id, String apartado) {
		for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID());
			if (suyas != null) {
				suyas.computeIfPresent(id, (k, p) -> {
					if (p.que.apartado().equals(apartado)) {
						return p;
					}
					PeticionPayload que = p.que.titulada(apartado);
					mandar(j, que.con(p.quedan()));
					return new Peticion(que, p.acepta, p.rechaza, p.hasta, p.viaje);
				});
			}
		}
	}

	/** Le queda menos tiempo que al empezar. */
	static void acortar(String id, int tics) {
		for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID());
			if (suyas != null) {
				suyas.computeIfPresent(id, (k, p) -> {
					mandar(j, p.que.con(tics));
					return new Peticion(p.que, p.acepta, p.rechaza, ahora() + tics, p.viaje);
				});
			}
		}
	}

	private static void mandar(ServerPlayer j, PeticionPayload que) {
		if (ServerPlayNetworking.canSend(j, PeticionPayload.TYPE)) {
			ServerPlayNetworking.send(j, que);
		} else if (que.quedan() <= 0) {
			AvisosBedrock.quitar(j, que.id());
		} else if (AvisosBedrock.puede(j)) {
			String id = que.id(), figura = AvisosBedrock.figura(id.startsWith(IDA) || id.startsWith(VIAJE) ? "viaje" : que.figura().isEmpty() ? "amigos" : que.figura());
			// Con el nombre del evento más largo no cabe cuántos van: lo dice al abrirla.
			String apartado = que.apartado().length() > CABECERA ? que.apartado().split(" · ")[0] : que.apartado();
			AvisosBedrock.poner(j, id, new AvisosBedrock.Carta(
				id.startsWith(IDA) ? AvisosBedrock.ROJA : AvisosBedrock.AZUL, figura, apartado, que.titulo(), que.detalle(), "", id.equals(Juegos.APUNTADO) ? AvisosBedrock.VER : id.equals(Recorrido.TARJETA) ? AvisosBedrock.GUIAR : AvisosBedrock.RESPONDER, que.quedan(), que.total(), q -> abrir(q, id)
			));
		}
	}

	/** En Bedrock, el formulario que la contesta. Cerrarlo no la pierde: la tarjeta sigue ahí hasta que caduca. */
	private static void abrir(ServerPlayer j, String id) {
		Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID());
		Peticion p = suyas == null ? null : suyas.get(id);
		if (id.equals(Juegos.APUNTADO)) {
			MenuJuegos.abrir(j); // Quiénes van, y salir de la lista.
		} else if (p == null || p.quedan() <= 0) {
			j.sendSystemMessage(Texto.de("&fEsta petición ha caducado"), true);
		} else {
			Formularios.lista(j, Texto.de(p.que.apartado()), Formularios.texto(j, Texto.de("&f&l" + p.que.titulo() + "&r\n&f" + p.que.detalle())), List.of(
				new Formularios.Boton("§f" + p.que.aceptar(), "ui/confirm", () -> contestar(j, id, true)),
				new Formularios.Boton("§f" + p.que.rechazar(), "ui/cancel", () -> contestar(j, id, false)),
				AvisosBedrock.perfil(j)
			), () -> true, () -> {
			});
		}
	}

	/** Si tiene alguna por contestar: las que son para todos esperan. */
	static boolean pendiente(ServerPlayer j) {
		Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID());
		return suyas != null && suyas.values().stream().anyMatch(p -> p.quedan() > 0);
	}

	private static void contestar(ServerPlayer j, String id, boolean acepta) {
		if (id.startsWith(Votacion.TARJETA)) {
			Juegos.contestar(j, id, acepta);
			return;
		}
		Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID());
		Peticion p = suyas == null ? null : suyas.get(id);
		if (p == null || p.quedan() <= 0) {
			j.sendSystemMessage(Texto.de("&fEsta petición ha caducado"), true);
			return;
		}
		boolean pelea = Combate.enCombate(j);
		if (acepta && !id.startsWith(GRUPO) && (pelea || Juegos.juega(j))) { // No se pierde: la tarjeta vuelve con el tiempo que le quede.
			j.sendSystemMessage(Texto.de(pelea ? "&cEstás en combate: acepta cuando termine" : "&cEstás en una partida: acepta cuando termine"), true);
			mandar(j, p.que.con(p.quedan()));
			return;
		}
		if (acepta && id.equals(Juegos.INVITACION) && !Viajes.estaEnCasa(j)) {
			desdeFuera(j, suyas, p);
			return;
		}
		suyas.remove(id); // La de quien ya está apuntado vuelve sola mientras siga en la lista.
		AvisosBedrock.quitar(j, id);
		if (!acepta && id.equals(Juegos.INVITACION)) {
			Juegos.callar(j);
		} else if (!acepta && id.equals(Concurso.TARJETA)) {
			Concurso.callar(j);
		}
		String orden = acepta ? p.acepta : p.rechaza;
		if (!orden.isEmpty()) {
			CalvosCraft.servidor().getCommands().performPrefixedCommand(j.createCommandSourceStack(), orden);
		}
		if (acepta && id.equals(Juegos.INVITACION) && Juegos.espera(j)) { // No ha podido apuntarse, y ya sabe por qué: la tarjeta vuelve.
			suyas.put(id, p);
			mandar(j, p.que.con(p.quedan()));
		}
	}

	/** Los juegos son en la ciudad. La tarjeta no se pierde: ofrece ir, y al llegar queda apuntado. */
	private static void desdeFuera(ServerPlayer j, Map<String, Peticion> suyas, Peticion p) {
		String id = p.que.id();
		if (!p.viaje) {
			PeticionPayload que = p.que.con("Se juega en la ciudad. Acepta de nuevo para ir y apuntarte.", "Ir a la ciudad", p.quedan());
			suyas.put(id, new Peticion(que, p.acepta, p.rechaza, p.hasta, true));
			mandar(j, que);
			if (AvisosBedrock.puede(j)) {
				abrir(j, id);
			}
			return;
		}
		Juegos.viajar(j); // Al llegar y apuntarse, se retira; si el viaje se cancela, vuelve.
	}

	/** Se ha quedado sin ir: la tarjeta sale otra vez. */
	static void repetir(ServerPlayer j, String id) {
		Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID());
		Peticion p = suyas == null ? null : suyas.get(id);
		if (p != null && p.quedan() > 0) {
			mandar(j, p.que.con(p.quedan()));
		}
	}

	private static void tic(MinecraftServer servidor) {
		if (servidor.getTickCount() % REPASO != 0 || PENDIENTES.isEmpty()) {
			return;
		}
		PENDIENTES.values().forEach(suyas -> suyas.values().removeIf(p -> p.quedan() <= 0));
		PENDIENTES.values().removeIf(Map::isEmpty);
	}

	// --- Las de otros mods ----------------------------------------------------------------------------

	/** La petición de teletransporte de Solstice. */
	public static boolean viaje(ServerPlayer j, ServerPlayer quien, boolean aqui, int segundos) {
		String nombre = quien.getGameProfile().name();
		retirar(quien, IDA + j.getUUID()); // Lo que ha pasado con el viaje anterior ya no importa.
		retirar(j, IDA + quien.getUUID());
		return mostrar(
			j, new PeticionPayload(viaje(quien.getUUID()), "", quien.getUUID(), "Teletransporte", nombre, aqui ? "Quiere que vayas a su posición." : "Quiere venir a tu posición.", "Aceptar", "Rechazar", segundos * 20, segundos * 20),
			Nombres.boton("/tpaccept " + nombre), Nombres.boton("/tpdeny " + nombre)
		);
	}

	/** Segundos entre dos peticiones de teletransporte: de cualquiera, de la misma persona, y de la misma persona a la misma. */
	private static final int ENTRE_TODOS = 2, PROPIA = 20, REPETIDA = 60;
	/** Hasta qué tic hay que esperar. No se borra al salir: volver a entrar no salta la espera. */
	private static final Map<String, Integer> ESPERAS = new HashMap<>();

	/** Antes de enviar una petición de teletransporte. Los administradores no esperan. @return si puede enviarla; si no, ya se le ha dicho cuánto falta */
	public static boolean puedePedirViaje(ServerPlayer j, ServerPlayer a) {
		if (Ordenes.admin(j.createCommandSourceStack())) {
			return true;
		}
		int ahora = ahora();
		ESPERAS.values().removeIf(t -> t <= ahora);
		String suya = j.getUUID().toString(), repetida = pareja(j, a);
		int propia = ESPERAS.getOrDefault(suya, ahora), misma = ESPERAS.getOrDefault(repetida, ahora), hasta = Math.max(Math.max(propia, misma), ESPERAS.getOrDefault("", ahora));
		if (hasta > ahora) {
			String cual = misma > propia ? "Podrás enviar otra petición a " + a.getGameProfile().name() : "Podrás enviar otra petición";
			j.sendSystemMessage(Texto.de("&f" + cual + " en &e" + (hasta - ahora + 19) / 20 + " s"), true);
			return false;
		}
		ESPERAS.put("", ahora + ENTRE_TODOS * 20);
		ESPERAS.put(suya, ahora + PROPIA * 20);
		ESPERAS.put(repetida, ahora + REPETIDA * 20);
		return true;
	}

	/** Quien la acepta no se siente molesto: solo queda la espera corta. */
	public static void viajeAceptado(ServerPlayer j, ServerPlayer quien) {
		ESPERAS.remove(pareja(quien, j));
		Viajes.acordar(quien, j);
	}

	/** Si ve la tarjeta que sigue un teletransporte. Un modpack anterior no sabe dibujarla. */
	static boolean sigueViaje(ServerPlayer j) {
		return Notificaciones.quiere(j, Notificaciones.Tipo.AMIGOS) && (AvisosBedrock.puede(j) || Modpack.de(j) == Modpack.Estado.AL_DIA);
	}

	/** Cómo va el viaje de quien viene. Es la misma tarjeta de principio a fin, y no se contesta. @param estado {@link #VA}, {@link #LLEGA} o {@link #CANCELADO} */
	static void viajando(ServerPlayer j, ServerPlayer quien, String estado, String apartado, String detalle, int quedan, int total) {
		String id = IDA + quien.getUUID(), nombre = quien.getGameProfile().name();
		if (AvisosBedrock.puede(j)) {
			AvisosBedrock.poner(j, id, new AvisosBedrock.Carta(
				estado.equals(VA) ? AvisosBedrock.AZUL : estado.equals(LLEGA) ? AvisosBedrock.VERDE : AvisosBedrock.ROJA, AvisosBedrock.figura("viaje"), apartado, nombre, detalle, "", "", quedan, total, null
			));
		} else {
			ServerPlayNetworking.send(j, new PeticionPayload(id, estado, quien.getUUID(), apartado, nombre, detalle, "", "", quedan, total));
		}
	}

	/** El viaje se ha cancelado y quien envió la petición puede repetirla desde la tarjeta. @return false si no la ve */
	static boolean ofrecer(ServerPlayer j, ServerPlayer a, String detalle, String orden) {
		return mostrar(j, new PeticionPayload(IDA + a.getUUID(), CANCELADO, a.getUUID(), "Viaje cancelado", a.getGameProfile().name(), detalle, "Enviar otra", "Ahora no", OTRA, OTRA), orden, "");
	}

	/** Se la habían aceptado y el viaje se ha cancelado: no tiene que esperar para enviar otra. */
	static void puedeRepetir(ServerPlayer j) {
		ESPERAS.remove(j.getUUID().toString());
	}

	private static String pareja(ServerPlayer de, ServerPlayer a) {
		return de.getUUID() + " " + a.getUUID();
	}

	public static void viajeContestado(ServerPlayer j, ServerPlayer quien) {
		quitar(j, viaje(quien.getUUID()));
	}

	/** La invitación a un grupo de Simple Voice Chat llega como un mensaje con un botón, que lleva la orden para entrar. */
	public static boolean voz(ServerPlayer j, Component mensaje) {
		if (!(mensaje.getContents() instanceof TranslatableContents t) || !t.getKey().equals("message.voicechat.invite") || t.getArgs().length < 3) {
			return false;
		}
		String[] orden = {null};
		if (t.getArgs()[2] instanceof Component boton) {
			boton.visit((estilo, texto) -> {
				if (estilo.getClickEvent() instanceof ClickEvent.RunCommand c) {
					orden[0] = c.command();
				}
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
		}
		if (orden[0] == null) {
			return false;
		}
		String quien = texto(t.getArgs()[0]), grupo = texto(t.getArgs()[1]);
		return mostrar(
			j, new PeticionPayload(GRUPO + quien, "musica", null, "Grupo de voz", grupo, quien + " te invita a su grupo de voz.", "Entrar", "Ahora no", VOZ, VOZ), orden[0], ""
		);
	}

	private static String texto(Object que) {
		return que instanceof Component c ? c.getString() : String.valueOf(que);
	}
}
