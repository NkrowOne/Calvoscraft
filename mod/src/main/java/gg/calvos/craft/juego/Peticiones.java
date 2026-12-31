package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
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
import net.minecraft.world.phys.Vec3;

/**
 * Todo lo que alguien puede aceptar o rechazar: unirse a los juegos, un teletransporte, un grupo de voz.
 * Con el modpack es una tarjeta en una esquina que se contesta con una tecla (cliente/Tarjetas); en Bedrock, un formulario que espera a que el jugador se detenga.
 * Las de los juegos y del concurso son para todos y no deben molestar: salen pequeñas y se amplían con la tecla; en Bedrock, solo la línea del chat.
 * Sin el modpack, {@link #mostrar} devuelve false y quien llama manda sus botones al chat.
 * Lo que solo informa, como un lugar descubierto, va con {@link #avisar}: una tarjeta dorada y sin teclas, que se apila con las demás y se retira sola.
 */
public final class Peticiones {
	/** Lo que se tiene en cuenta como quieto antes de abrir un formulario en Bedrock, en tics. */
	private static final int QUIETO = 20;
	private static final int VOZ = 60 * 20;
	private static final String GRUPO = "voz:";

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
	/** De quien juega en Bedrock: las que ya ha visto en un formulario, y dónde estaba al mirarlo por última vez. */
	private static final Map<UUID, Map<String, Peticion>> VISTAS = new HashMap<>();
	private static final Map<UUID, Vec3> SITIOS = new HashMap<>();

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
		ServerPlayConnectionEvents.DISCONNECT.register((conexion, servidor) -> {
			UUID id = conexion.getPlayer().getUUID();
			PENDIENTES.remove(id);
			VISTAS.remove(id);
			SITIOS.remove(id);
			servidor.getPlayerList().getPlayers().forEach(j -> quitar(j, viaje(id)));
		});
		ServerTickEvents.END_SERVER_TICK.register(Peticiones::tic);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static String viaje(UUID quien) {
		return "viaje:" + quien;
	}

	/** @return si ya no hace falta decirlo en el chat */
	static boolean mostrar(ServerPlayer j, PeticionPayload que, String acepta, String rechaza) {
		return mostrar(j, que, acepta, rechaza, false);
	}

	/** De qué tipo de avisos es; null si no se puede silenciar, como la de quien ya se ha apuntado. */
	private static Notificaciones.Tipo tipo(String id) {
		return switch (id.split(":", 2)[0]) {
			case "viaje", "voz", "amistad", "partida", "sitio" -> Notificaciones.Tipo.AMIGOS;
			case Concurso.TARJETA, Juegos.INVITACION -> Notificaciones.Tipo.EVENTOS;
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
		if (!tarjeta && !Bedrock.es(j)) {
			return false;
		}
		Map<String, Peticion> suyas = PENDIENTES.computeIfAbsent(j.getUUID(), k -> new LinkedHashMap<>());
		suyas.remove(que.id()); // La que se repite pasa al final, con todo su tiempo.
		suyas.put(que.id(), new Peticion(que, acepta, rechaza, ahora() + que.quedan(), viaje));
		if (tarjeta) {
			ServerPlayNetworking.send(j, que);
		}
		return tarjeta;
	}

	/** Una tarjeta que informa de algo y se retira sola. @return si la ha visto; si no (juega sin el modpack o en Bedrock), quien llama lo dice de otra manera */
	static boolean avisar(ServerPlayer j, AvisoPayload que) {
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

	/** Todas las de una clase, que empiezan igual y llevan detrás de quién son. */
	static void quitarTodas(ServerPlayer j, String empieza) {
		List.copyOf(PENDIENTES.getOrDefault(j.getUUID(), Map.of()).keySet()).stream().filter(id -> id.startsWith(empieza)).forEach(id -> quitar(j, id));
	}

	/** Si ve las tarjetas: lleva el modpack. */
	static boolean conTarjetas(ServerPlayer j) {
		return ServerPlayNetworking.canSend(j, PeticionPayload.TYPE);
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
		if (servidor.getTickCount() % QUIETO != 0 || PENDIENTES.isEmpty()) {
			return;
		}
		PENDIENTES.values().forEach(suyas -> suyas.values().removeIf(p -> p.quedan() <= 0));
		PENDIENTES.values().removeIf(Map::isEmpty);
		for (UUID id : List.copyOf(PENDIENTES.keySet())) {
			ServerPlayer j = servidor.getPlayerList().getPlayer(id);
			if (j != null && Bedrock.es(j)) {
				formulario(j);
			}
		}
	}

	/** Un formulario ocupa toda la pantalla: solo se abre a quien está quieto, en el suelo, sin combatir y sin otro menú abierto. */
	private static void formulario(ServerPlayer j) {
		Vec3 antes = SITIOS.put(j.getUUID(), j.position());
		if (!j.position().equals(antes) || !j.onGround() || j.isUsingItem() || Combate.enCombate(j) || j.tickCount - j.getLastHurtByMobTimestamp() < 100 && j.getLastHurtByMob() != null || Formularios.ocupado(j)) {
			return;
		}
		Map<String, Peticion> suyas = PENDIENTES.get(j.getUUID()), vistas = VISTAS.computeIfAbsent(j.getUUID(), k -> new HashMap<>());
		vistas.values().retainAll(suyas.values());
		for (Peticion p : suyas.values()) {
			if (p.que.id().equals(Juegos.INVITACION) || p.que.id().equals(Juegos.APUNTADO) || p.que.id().equals(Concurso.TARJETA) || vistas.put(p.que.id(), p) == p) { // Las que son para todos no abren nada: basta con la línea del chat.
				continue;
			}
			String id = p.que.id();
			Formularios.lista(j, Texto.de(p.que.apartado()), "§f§l" + p.que.titulo() + "§r\n§f" + p.que.detalle(), List.of(
				new Formularios.Boton(p.que.aceptar(), "ui/confirm", () -> contestar(j, id, true)),
				new Formularios.Boton(p.que.rechazar(), "ui/cancel", () -> contestar(j, id, false))
			), () -> true, () -> {});
			return;
		}
	}

	// --- Las de otros mods ----------------------------------------------------------------------------

	/** La petición de teletransporte de Solstice. */
	public static boolean viaje(ServerPlayer j, ServerPlayer quien, boolean aqui, int segundos) {
		String nombre = quien.getGameProfile().name();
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
