package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.LlaveAmigosPayload;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ClientboundStatusResponsePacket;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.network.protocol.status.ServerboundStatusRequestPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerStatusPacketListenerImpl;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Los amigos en CalvosCraft Launcher: la misma lista del juego ({@link Amistades}), sin entrar en él. El launcher pregunta por el puerto del juego, como
 * cualquiera que mira cuántos hay conectados, con la petición firmada en el lugar de la dirección. La respuesta va donde la frase de la lista de servidores.
 * El formato está en RELEVO.md, apartado «Amigos en el launcher»; al otro lado, en CalvosCraft-Launcher, src-tauri/src/social.rs.
 *
 * Cada cuenta firma con su llave, que recibe al entrar con la sesión iniciada. Sale de un secreto del servidor y de su contraseña: al cambiarla, la anterior no vale.
 */
public final class AccesoLauncher {
	private static final String INICIO = "calvoscraft-amigos/";
	private static final Pattern PREGUNTA = Pattern.compile("(calvoscraft-amigos/1/([0-9a-f]{32})/(\\d{13})/([a-z]{3,8})/([.A-Za-z0-9_-]{1,32}))/([0-9a-f]{64})");
	private static final Pattern ID = Pattern.compile("[0-9a-f]{32}");
	private static final Gson GSON = new Gson();
	/** Lo que puede ir mal el reloj de quien pregunta. */
	private static final long MARGEN = 2 * 60_000L;
	/** Lo que se atiende en ese tiempo: en total, a cada conexión y a cada cuenta. El launcher pregunta cada treinta segundos y al buscar o cambiar algo. */
	private static final long RATO = 10_000L;
	private static final int TOTAL = 400, CONEXION = 100, CUENTA = 30;
	/** En cada respuesta caben 32 767 letras; por persona salen unas 70. */
	private static final int CABEN = 400, HALLADOS = 12;
	private static final Map<String, long[]> CUPOS = new HashMap<>();
	/** Las firmas que han cambiado algo, hasta que caducan: quien copiase una petición no podría repetirla. */
	private static final Map<String, Long> USADAS = new HashMap<>();
	/** Con qué contraseña se ha calculado la llave que tiene cada uno de los conectados. */
	private static final Map<UUID, String> ENTREGADAS = new HashMap<>();
	private static byte[] secreto;

	/** Lo guarda Gson en world/calvoscraft/launcher.json. */
	private static final class Guardado {
		String secreto;
	}

	private AccesoLauncher() {
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(LlaveAmigosPayload.TYPE, LlaveAmigosPayload.STREAM_CODEC);
	}

	public static void cargar(MinecraftServer s) {
		Path archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/launcher.json");
		secreto = null;
		try {
			if (Files.exists(archivo)) {
				Guardado g = GSON.fromJson(Files.readString(archivo), Guardado.class);
				secreto = g == null || g.secreto == null ? null : HexFormat.of().parseHex(g.secreto);
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede leer el secreto del launcher: se crea otro, y cada jugador recibirá su llave al entrar", e);
		}
		if (secreto == null || secreto.length < 32) {
			secreto = new byte[32];
			new SecureRandom().nextBytes(secreto);
			Guardado g = new Guardado();
			g.secreto = HexFormat.of().formatHex(secreto);
			try {
				Archivos.escribir(archivo, GSON.toJson(g));
			} catch (IOException e) {
				CalvosCraft.LOG.error("No se ha podido guardar el secreto del launcher", e);
			}
		}
	}

	// ---- La llave ----

	/** Al entrar y al cambiar la contraseña. Solo a quien ha abierto el juego con el launcher: a los demás no les sirve. */
	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % 20 != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j) && Acceso.conLauncher(j) && ServerPlayNetworking.canSend(j, LlaveAmigosPayload.TYPE)) {
				String clave = Sesion.guardada(j);
				if (clave != null && !clave.equals(ENTREGADAS.put(j.getUUID(), clave))) {
					ServerPlayNetworking.send(j, new LlaveAmigosPayload(HexFormat.of().formatHex(llave(j.getUUID(), clave))));
				}
			}
		}
	}

	public static void olvidar(UUID id) {
		ENTREGADAS.remove(id);
	}

	private static byte[] llave(UUID id, String clave) {
		return firmar(secreto, "amigos/" + id + "/" + clave);
	}

	private static byte[] firmar(byte[] llave, String texto) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(llave, "HmacSHA256"));
			return mac.doFinal(texto.getBytes(StandardCharsets.UTF_8));
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	// ---- La conexión, en el hilo de red ----

	public static boolean es(String direccion) {
		return direccion.startsWith(INICIO);
	}

	/** Ocupa el sitio de la respuesta normal: la prepara el hilo del servidor y sale cuando está. */
	public static final class Escucha extends ServerStatusPacketListenerImpl {
		private final MinecraftServer servidor;
		private final Connection conexion;
		private final String direccion;
		private boolean preguntado;

		public Escucha(MinecraftServer servidor, Connection conexion, String direccion) {
			super(null, conexion);
			this.servidor = servidor;
			this.conexion = conexion;
			this.direccion = direccion;
		}

		@Override
		public void handleStatusRequest(ServerboundStatusRequestPacket p) {
			if (this.preguntado) {
				this.conexion.disconnect(Component.empty());
				return;
			}
			this.preguntado = true;
			Consumer<JsonObject> enviar = o -> this.conexion.send(new ClientboundStatusResponsePacket(
				new ServerStatus(Component.literal(GSON.toJson(o)), Optional.empty(), Optional.empty(), Optional.empty(), false)
			));
			SocketAddress desde = this.conexion.getRemoteAddress();
			if (!cabe(desde instanceof InetSocketAddress ip && ip.getAddress() != null ? ip.getAddress().getHostAddress() : "")) {
				enviar.accept(error("espera", ""));
				return;
			}
			this.servidor.execute(() -> {
				if (this.conexion.isConnected()) {
					enviar.accept(responder(this.servidor, this.direccion));
				}
			});
		}
	}

	private static boolean cabe(String conexion) {
		synchronized (CUPOS) {
			return cupo("de " + conexion, CONEXION) && cupo("", TOTAL);
		}
	}

	private static boolean cupo(String quien, int cuantas) {
		long t = System.currentTimeMillis();
		if (CUPOS.size() > 1000) {
			CUPOS.values().removeIf(van -> t - van[0] >= RATO);
		}
		long[] van = CUPOS.computeIfAbsent(quien, k -> new long[] {t, 0});
		if (t - van[0] >= RATO) {
			van[0] = t;
			van[1] = 0;
		}
		return ++van[1] <= cuantas;
	}

	// ---- La respuesta, en el hilo del servidor ----

	private static JsonObject responder(MinecraftServer s, String direccion) {
		try {
			return atender(s, direccion);
		} catch (RuntimeException e) {
			CalvosCraft.LOG.error("No se ha podido atender al launcher", e);
			return error("no", "El servidor no ha podido hacerlo. Inténtalo más tarde.");
		}
	}

	private static JsonObject atender(MinecraftServer s, String direccion) {
		Matcher m = PREGUNTA.matcher(direccion);
		if (!m.matches()) {
			return error("no", "Actualiza CalvosCraft Launcher para ver aquí a tus amigos.");
		}
		UUID yo = id(m.group(2));
		String que = m.group(4), quien = m.group(5), firma = m.group(6);
		String clave = Parcelas.perfil(yo).isEmpty() ? null : Sesion.guardada(Parcelas.nombre(yo));
		if (clave == null || !MessageDigest.isEqual(firmar(llave(yo, clave), m.group(1)), HexFormat.of().parseHex(firma))) {
			return error("llave", "");
		}
		long ahora = System.currentTimeMillis(), hora = Long.parseLong(m.group(3));
		if (Math.abs(ahora - hora) > MARGEN) {
			return error("hora", "");
		}
		synchronized (CUPOS) {
			if (!cupo("cuenta " + yo, CUENTA)) {
				return error("espera", "");
			}
		}
		if (s.getPlayerList().getBans().isBanned(new NameAndId(yo, Parcelas.nombre(yo)))) {
			return error("no", "Esta cuenta tiene prohibida la entrada en CalvosCraft.");
		}
		if (que.equals("ver")) {
			return lista(yo, "");
		}
		if (que.equals("buscar")) {
			JsonObject o = lista(yo, "");
			Set<UUID> suyos = Amistades.amigos(yo), recibidas = Amistades.recibidas(yo), enviadas = Amistades.enviadas(yo);
			JsonArray hallados = new JsonArray();
			Buscador.buscar(yo, quien).stream().limit(HALLADOS).forEach(h -> hallados.add(persona(
				h.id(), h.nombre(), suyos.contains(h.id()) ? "amigo" : recibidas.contains(h.id()) ? "recibida" : enviadas.contains(h.id()) ? "enviada" : "nada", h.enLinea()
			)));
			o.add("hallados", hallados);
			return o;
		}
		Amistades.Accion accion = accion(que);
		if (accion == null) {
			return error("no", "Actualiza CalvosCraft Launcher para hacer esto.");
		}
		USADAS.values().removeIf(hasta -> hasta < ahora);
		if (USADAS.putIfAbsent(firma, hora + MARGEN) != null) {
			return error("no", "Ese cambio ya estaba hecho.");
		}
		UUID otro = ID.matcher(quien).matches() ? id(quien) : Buscador.elegido(quien);
		Amistades.Resultado r = otro == null ? Amistades.Resultado.NO_ESTA : Amistades.hacer(accion, yo, otro);
		JsonObject o = lista(yo, Amistades.texto(accion, r, otro == null ? quien : Parcelas.nombre(otro)));
		if (!r.bien()) {
			o.addProperty("ok", false);
			o.addProperty("error", "no");
		}
		return o;
	}

	private static Amistades.Accion accion(String que) {
		for (Amistades.Accion a : Amistades.Accion.values()) {
			if (a.name().toLowerCase(Locale.ROOT).equals(que)) {
				return a;
			}
		}
		return null;
	}

	private static UUID id(String sinGuiones) {
		return new UUID(Long.parseUnsignedLong(sinGuiones, 0, 16, 16), Long.parseUnsignedLong(sinGuiones, 16, 32, 16));
	}

	private static JsonObject base(boolean ok, String mensaje) {
		JsonObject o = new JsonObject();
		o.addProperty("v", 1);
		o.addProperty("ahora", System.currentTimeMillis());
		o.addProperty("ok", ok);
		o.addProperty("mensaje", mensaje);
		return o;
	}

	private static JsonObject error(String cual, String mensaje) {
		JsonObject o = base(false, mensaje);
		o.addProperty("error", cual);
		return o;
	}

	private static JsonObject lista(UUID yo, String mensaje) {
		JsonArray l = new JsonArray();
		anadir(l, yo, Amistades.recibidas(yo), "recibida");
		anadir(l, yo, Amistades.ordenados(yo), "amigo");
		anadir(l, yo, Amistades.enviadas(yo), "enviada");
		JsonObject o = base(true, mensaje);
		o.add("lista", l);
		return o;
	}

	private static void anadir(JsonArray l, UUID yo, Iterable<UUID> quienes, String trato) {
		for (UUID id : quienes) {
			if (l.size() < CABEN && Parcelas.perfil(id).isPresent()) {
				l.add(persona(id, Parcelas.nombre(id), trato, Amistades.enLinea(yo, id)));
			}
		}
	}

	private static JsonArray persona(UUID id, String nombre, String trato, boolean enLinea) {
		JsonArray p = new JsonArray();
		for (String s : List.of(id.toString().replace("-", ""), nombre, trato)) {
			p.add(s);
		}
		p.add(enLinea ? 1 : 0);
		return p;
	}
}
