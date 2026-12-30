package rodaje.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import rodaje.Reloj;

/** Lee las órdenes de «ordenes.txt» y rueda los planos de la carpeta «planos», fotograma a fotograma. */
public final class Director implements ClientModInitializer {
	static final Logger LOG = LoggerFactory.getLogger("Rodaje");

	/** Todo se lee y se escribe dentro de la carpeta del juego. */
	private static Path ruta(String s) {
		return Minecraft.getInstance().gameDirectory.toPath().resolve(s);
	}

	private enum Fase {
		LIBRE, CARGA, RUEDA, VACIA
	}

	public static float paso;
	public static float parcial;
	public static int ticks;
	public static int ancho = Integer.getInteger("rodaje.ancho", 0);
	public static int alto = Integer.getInteger("rodaje.alto", 0);
	private static final Enlace ENLACE = new Enlace();
	private static final Deque<String> COLA = new ArrayDeque<>();
	private static Fase fase = Fase.LIBRE;
	private static long espera;
	private static volatile int ultimoPing;

	private static Toma toma;
	private static Jugador jugador;
	private static Grabador grabador;
	private static PrintWriter hojaCamara;
	private static Camara.Vista vista;
	private static double video, juegoAntes, ticksAntes;
	private static int n, hechos, tickCliente;
	private static long empezo;

	/** Paradas de la carga: segundos del plano por los que hay que pasar. */
	private static final Deque<Double> PARADAS = new ArrayDeque<>();
	private static int quietos, vueltas;
	private static final Deque<com.google.gson.JsonObject> FUEGOS = new ArrayDeque<>();
	private static long desdeCuando;
	private static String foto;
	private static final Map<String, Integer> QUIEN = new HashMap<>();

	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(EntityTypes.INTERACTION, Mallas.Dibujante::new);
		ClientReceiveMessageEvents.GAME.register((m, o) -> decir((o ? "[barra] " : "[chat] ") + m.getString()));
		ClientTickEvents.START_CLIENT_TICK.register(mc -> {
			if (mc.player == null) {
				return;
			}
			if (fase == Fase.RUEDA) {
				tickCliente++;
				if (jugador != null) {
					jugador.tick(mc, tickCliente / 20.0 - toma.antes);
				}
			}
			if (vista != null && vista.libre && mc.player.isSpectator()) {
				mc.player.setPos(vista.x, vista.y - mc.player.getEyeHeight(), vista.z);
				mc.player.setOldPosAndRot();
				mc.player.setDeltaMovement(Vec3.ZERO);
			}
		});
	}

	public static void decir(String s) {
		LOG.info(s);
		try {
			Files.writeString(ruta("salida.txt"), s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			LOG.warn("No se pudo escribir la salida", e);
		}
	}

	public static boolean parado() {
		return fase == Fase.RUEDA && Reloj.manual();
	}

	public static Camara.Vista vista() {
		return vista;
	}

	static double video() {
		return video;
	}

	public static void ping(int id) {
		if ((id & 0xff000000) == 0x52000000) {
			ultimoPing = id & 0xffffff;
		}
	}

	static Entity entidad(String nombre) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return null;
		}
		Integer id = QUIEN.get(nombre);
		if (id != null) {
			Entity e = mc.level.getEntity(id);
			if (e != null && !e.isRemoved()) {
				return e;
			}
		}
		for (Player p : mc.level.players()) {
			if (nombre.equals("@yo") ? p == mc.player : p.getGameProfile().name().equals(nombre)) {
				QUIEN.put(nombre, p.getId());
				return p;
			}
		}
		if (nombre.startsWith("!")) { // El más cercano de un tipo: «!zombie».
			Entity mejor = null;
			for (Entity e : mc.level.entitiesForRendering()) {
				if (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(nombre.substring(1))
					&& e.isAlive() && (mejor == null || e.distanceTo(mc.player) < mejor.distanceTo(mc.player))) {
					mejor = e;
				}
			}
			return mejor;
		}
		return null;
	}

	/** El plano puede pedir que un personaje salga sin su peluca: "sinPeluca": "NOMBRE". */
	static boolean sinPeluca(String nombre) {
		return toma != null && toma.o.has("sinPeluca") && toma.o.get("sinPeluca").getAsString().equals(nombre);
	}

	/** "ocultos": "NOMBRE NOMBRE": están en el mundo, pero no se ven. */
	public static boolean oculto(String nombre) {
		return toma != null && toma.o.has("ocultos") && (" " + toma.o.get("ocultos").getAsString() + " ").contains(" " + nombre + " ");
	}

	public static boolean sinCarteles() {
		return toma != null && toma.o.has("sinCarteles");
	}

	public static boolean sinAviso() {
		return toma != null && toma.o.has("sinAviso");
	}

	/** Justo antes de dibujar, con los ticks ya hechos. */
	public static void justoAntes(Minecraft mc) {
		if (toma != null && fase != Fase.LIBRE) {
			Cosas.mover(video);
			Mallas.mover();
		}
	}

	/** Al principio de cada vuelta del juego. */
	public static void antes(Minecraft mc) {
		if (mc.gui.overlay() != null) {
			return;
		}
		try {
			switch (fase) {
				case LIBRE -> libre(mc);
				case CARGA -> cargar(mc);
				case RUEDA -> fotograma(mc);
				case VACIA -> {
					if (grabador.todoLlegado()) {
						acabar(mc);
					}
				}
			}
		} catch (Throwable e) {
			LOG.error("Rodaje interrumpido", e);
			decir("ERROR " + e);
			abortar(mc);
		}
	}

	private static void abortar(Minecraft mc) {
		Reloj.soltar();
		fase = Fase.LIBRE;
		Sonidos.hoja = null;
		try {
			ENLACE.pedir("soltar", "");
			ENLACE.pedir("corten", "");
		} catch (IOException e) {
			LOG.warn("El servidor de rodaje no contesta", e);
		}
		Jugador.soltarTodo(mc);
		toma = null;
		jugador = null;
		foto = null;
	}

	private static void libre(Minecraft mc) throws Exception {
		Path ordenes = ruta("ordenes.txt");
		if (Files.exists(ordenes)) {
			List<String> l = Files.readAllLines(ordenes);
			Files.delete(ordenes);
			COLA.addAll(l);
		}
		if (System.currentTimeMillis() < espera || COLA.isEmpty()) {
			return;
		}
		String l = COLA.poll().strip();
		if (!l.isEmpty() && !l.startsWith("#")) {
			orden(mc, l);
		}
	}

	private static void orden(Minecraft mc, String l) throws Exception {
		String[] p = l.split(" ", 2);
		String a = p.length > 1 ? p[1] : "";
		switch (p[0]) {
			case "conecta" -> {
				destino = a;
				conectar(mc);
			}
			case "espera" -> espera = System.currentTimeMillis() + Long.parseLong(a);
			case "dentro" -> { // Espera a estar en el mundo.
				if (mc.player == null || mc.level == null) {
					COLA.addFirst(l);
					espera = System.currentTimeMillis() + 300;
					if (mc.gui.screen() instanceof DisconnectedScreen) { // El servidor aún no estaba listo.
						espera += 2500;
						conectar(mc);
					}
				}
			}
			case "tam" -> {
				String[] q = a.split(" ");
				ancho = Integer.parseInt(q[0]);
				alto = Integer.parseInt(q[1]);
				mc.framebufferSizeChanged();
			}
			case "escala" -> {
				mc.options.guiScale().set(Integer.parseInt(a));
				mc.framebufferSizeChanged();
			}
			case "distancia" -> mc.options.renderDistance().set(Integer.parseInt(a));
			case "hud" -> hud(mc, a.equals("si"));
			case "servidor" -> decir(String.valueOf(ENLACE.pedir("cmd", List.of(a))));
			case "reparto" -> decir("nuevos: " + ENLACE.pedir("reparto", List.of(a.split(" "))));
			case "cmd" -> mc.player.connection.sendCommand(a);
			case "boton" -> decir("boton " + Jugador.boton(mc, a));
			case "cierra" -> mc.gui.setScreen(null);
			case "ventana" -> decir("ventana " + mc.gui.screen());
			case "donde" -> decir("pos " + mc.player.position() + " " + mc.level.dimension().identifier() + " " + mc.player.getYRot() + " " + mc.player.getXRot());
			case "shader" -> shader(a);
			case "captura" -> Screenshot.grab(mc.gameDirectory, a + ".png", mc.gameRenderer.mainRenderTarget(), 1, c -> {
			});
			case "rueda" -> preparar(mc, a.split(" "), null);
			case "foto" -> { // foto <plano> <t> <nombre>
				String[] q = a.split(" ");
				preparar(mc, new String[] {q[0]}, q[2]);
				PARADAS.clear();
				PARADAS.add(Double.parseDouble(q[1]));
			}
			case "mira" -> { // mira x y z yaw pitch fov nombre
				String[] q = a.split(" ");
				JsonObject o = JsonParser.parseString(String.format(Locale.ROOT, "{\"dura\":1,\"camara\":[{\"t\":0,\"p\":[%s,%s,%s],\"r\":[%s,%s,0],\"fov\":%s}]}", q[0], q[1], q[2], q[3], q[4], q[5])).getAsJsonObject();
				toma = new Toma(q[6], o, 60, 1, 0.5, 0, 1);
				arrancar(mc, q[6]);
				PARADAS.clear();
				PARADAS.add(0.0);
			}
			case "fin" -> mc.stop();
			default -> decir("¿" + l + "?");
		}
	}

	private static void conectar(Minecraft mc) {
		ServerData d = new ServerData("CalvosCraft", destino, ServerData.Type.OTHER);
		d.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
		ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(destino), d, false, null);
	}

	private static void shader(String nombre) throws ReflectiveOperationException {
		Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
		Object c = iris.getMethod("getIrisConfig").invoke(null);
		boolean si = !nombre.equals("no");
		if (si) {
			c.getClass().getMethod("setShaderPackName", String.class).invoke(c, nombre);
		}
		c.getClass().getMethod("setShadersEnabled", boolean.class).invoke(c, si);
		c.getClass().getMethod("save").invoke(c);
		iris.getMethod("reload").invoke(null);
	}

	private static void hud(Minecraft mc, boolean si) {
		if (mc.gui.hud.isHidden() == si) {
			mc.gui.hud.toggle();
		}
	}

	/** rueda <plano> [clave=valor…]: fps, muestras, obturador, desde, hasta, salida. */
	private static void preparar(Minecraft mc, String[] a, String nombreFoto) throws Exception {
		Map<String, String> v = new HashMap<>();
		for (int i = 1; i < a.length; i++) {
			String[] q = a[i].split("=", 2);
			v.put(q[0], q[1]);
		}
		JsonObject o = JsonParser.parseString(Files.readString(ruta("planos/" + a[0] + ".json"))).getAsJsonObject();
		toma = new Toma(v.getOrDefault("salida", a[0]), o, Double.parseDouble(v.getOrDefault("fps", "60")), Integer.parseInt(v.getOrDefault("muestras", "1")),
			Double.parseDouble(v.getOrDefault("obturador", "0.5")), Double.parseDouble(v.getOrDefault("desde", "0")), Double.parseDouble(v.getOrDefault("hasta", "999")));
		arrancar(mc, nombreFoto);
	}

	private static void arrancar(Minecraft mc, String nombreFoto) throws Exception {
		foto = nombreFoto;
		JsonObject o = toma.o;
		String yo = mc.player.getGameProfile().name();
		QUIEN.clear();
		List<String> c = new ArrayList<>();
		if (!toma.primera) {
			c.add("gamemode spectator " + yo);
		}
		if (o.has("ordenes")) {
			o.getAsJsonArray("ordenes").forEach(e -> c.add(e.getAsString().replace("@yo", yo)));
		}
		if (!c.isEmpty()) {
			String r = String.valueOf(ENLACE.pedir("cmd", c));
			if (o.has("ver")) {
				decir(r);
			}
		}
		ENLACE.pedir("plano", o);
		hud(mc, o.has("hud") && o.get("hud").getAsBoolean());
		int altura = alto > 0 ? alto : mc.getWindow().getHeight();
		int escala = Math.max(1, (int) Math.round(altura / 1080.0 * (o.has("escala") ? o.get("escala").getAsDouble() : 3))); // La interfaz se ve igual a cualquier resolución.
		if (mc.options.guiScale().get() != escala) {
			mc.options.guiScale().set(escala);
			mc.framebufferSizeChanged();
		}
		mc.gui.hud.clearTitles();
		if (mc.gui.screen() != null) {
			mc.gui.setScreen(null);
		}
		PARADAS.clear();
		if (toma.primera || o.has("sigue")) {
			PARADAS.add(0.0);
		} else {
			int k = Math.max(1, (int) Math.ceil(toma.dura / 0.5));
			for (int i = k; i >= 0; i--) { // Del final al principio: así acaba donde empieza el plano.
				PARADAS.add(toma.dura * i / k);
			}
		}
		quietos = vueltas = 0;
		desdeCuando = System.currentTimeMillis();
		jugador = null;
		fase = Fase.CARGA;
	}

	/** Pasa por todo el recorrido hasta que el terreno está dibujado entero. */
	private static void cargar(Minecraft mc) throws Exception {
		double t = PARADAS.peek();
		video = t;
		Cosas.poner(mc, toma.o);
		Mallas.poner(mc, toma.o);
		if (vueltas++ == 0 && !toma.primera) {
			vista = toma.camara.en(t, 1);
			String mundo = toma.o.has("mundo") ? toma.o.get("mundo").getAsString() : "minecraft:overworld";
			ENLACE.pedir("cmd", List.of(String.format(Locale.ROOT, "execute in %s run tp %s %.3f %.3f %.3f", mundo, mc.player.getGameProfile().name(), vista.x, vista.y - 1.62, vista.z)));
		}
		if (toma.primera) {
			vista = null;
		} else {
			vista = toma.camara.en(t, 1);
		}
		int radio = Math.min(mc.options.getEffectiveRenderDistance(), toma.o.has("radio") ? toma.o.get("radio").getAsInt() : 99) - 1;
		int cx = mc.player.chunkPosition().x(), cz = mc.player.chunkPosition().z(), faltan = 0;
		for (int x = -radio; x <= radio; x++) {
			for (int z = -radio; z <= radio; z++) {
				if (x * x + z * z <= radio * radio && mc.level.getChunkSource().getChunk(cx + x, cz + z, ChunkStatus.FULL, false) == null) {
					faltan++;
				}
			}
		}
		boolean listo = faltan == 0 && mc.levelRenderer.hasRenderedAllSections() && vueltas > 6;
		quietos = listo ? quietos + 1 : 0;
		long va = System.currentTimeMillis() - desdeCuando;
		boolean harto = va > (toma.o.has("paciencia") ? toma.o.get("paciencia").getAsLong() : 60000);
		int minimo = foto != null ? Integer.getInteger("rodaje.posado", 40) : 5;
		if (quietos < minimo && !harto) {
			return;
		}
		if (harto) {
			decir("Sin cargar del todo en " + t + ": faltan " + faltan + " trozos");
		}
		PARADAS.poll();
		vueltas = quietos = 0;
		desdeCuando = System.currentTimeMillis();
		if (foto != null) {
			String f = foto;
			Screenshot.grab(mc.gameDirectory, f + ".png", mc.gameRenderer.mainRenderTarget(), 1, c -> decir("foto " + f));
			foto = null;
			toma = null;
			fase = Fase.LIBRE;
			ENLACE.pedir("corten", "");
			Mallas.quitar(mc);
			Cosas.quitar(mc);
			return;
		}
		if (PARADAS.isEmpty()) {
			accion(mc);
		}
	}

	private static void accion(Minecraft mc) throws Exception {
		ENLACE.pedir("parar", "");
		Path d = Files.createDirectories(ruta("tomas"));
		grabador = new Grabador(d.resolve(toma.id + System.getProperty("rodaje.extension", ".mp4")), mc.gameRenderer.mainRenderTarget().width, mc.gameRenderer.mainRenderTarget().height, toma.fps, toma.muestras);
		Sonidos.hoja = new PrintWriter(d.resolve(toma.id + ".sonidos.jsonl").toFile(), StandardCharsets.UTF_8);
		hojaCamara = new PrintWriter(d.resolve(toma.id + ".camara.csv").toFile(), StandardCharsets.UTF_8);
		hojaCamara.println("t,juego,x,y,z,yaw,pitch,fov,roll");
		if (toma.o.has("jugador")) {
			jugador = new Jugador(toma.o.getAsJsonObject("jugador"));
		}
		Thread.sleep(150); // Lo que aún viaje por la red del último tick.
		mc.packetProcessor().processQueuedPackets();
		ultimoPing = 0;
		Reloj.instalar();
		Reloj.parar();
		ENLACE.pedir("accion", "");
		FUEGOS.clear();
		if (toma.o.has("fuegos")) {
			java.util.List<com.google.gson.JsonObject> l = new java.util.ArrayList<>();
			toma.o.getAsJsonArray("fuegos").forEach(e -> l.add(e.getAsJsonObject()));
			l.sort(java.util.Comparator.comparingDouble(e -> e.get("t").getAsDouble()));
			FUEGOS.addAll(l);
		}
		n = hechos = tickCliente = 0;
		video = -toma.antes;
		juegoAntes = -toma.antes;
		ticksAntes = 0;
		empezo = System.currentTimeMillis();
		fase = Fase.RUEDA;
		fotograma(mc);
	}

	private static void fotograma(Minecraft mc) throws Exception {
		grabador.comprobar();
		if (n >= toma.total()) {
			fase = Fase.VACIA;
			ticks = 0;
			return;
		}
		video = toma.video(n);
		Cosas.poner(mc, toma.o);
		Mallas.poner(mc, toma.o);
		mc.gui.toastManager().clear(); // Los avisos de logros taparían la imagen.
		if (toma.o.has("sinAviso")) {
			mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
			mc.gui.hud.getChat().clearMessages(true);
		}
		while (!FUEGOS.isEmpty() && FUEGOS.peek().get("t").getAsDouble() <= video + 1e-6) {
			Fuegos.lanzar(mc, FUEGOS.poll());
		}
		double g = toma.juego(video), t = (g + toma.antes) * 20;
		int debe = (int) Math.floor(t + 1e-6);
		ticks = debe - hechos;
		paso = (float) (t - ticksAntes);
		parcial = (float) Math.max(0, t - debe);
		Reloj.avanzar(Math.round((g - juegoAntes) * 1e9));
		for (int i = 0; i < ticks; i++) {
			hechos++;
			ENLACE.tic();
			long tope = System.nanoTime() + 30_000_000_000L;
			while (ultimoPing < hechos) {
				mc.packetProcessor().processQueuedPackets();
				if (System.nanoTime() > tope) {
					throw new IOException("El servidor no ha contestado al tick " + hechos + " (va por " + ultimoPing + ")");
				}
				Thread.sleep(0, 200_000);
			}
		}
		juegoAntes = g;
		ticksAntes = t;
		if (toma.camara != null) {
			vista = toma.camara.en(video, parcial);
		} else {
			vista = temblor(video);
		}
		if (jugador != null) {
			jugador.mirar(mc, g, parcial);
		}
	}

	/** En primera persona, la cámara es la del jugador; solo se le puede añadir pulso, golpes y zum. */
	private static Camara.Vista temblor(double t) {
		if (!toma.o.has("pulso") && !toma.o.has("golpes") && !toma.o.has("fov")) {
			return null;
		}
		JsonObject o = toma.o;
		if (!o.has("camara_")) {
			o.addProperty("camara_", true);
			JsonObject c = new JsonObject();
			JsonArray l = new JsonArray();
			JsonObject k = new JsonObject();
			k.addProperty("t", 0);
			JsonArray cero = new JsonArray();
			cero.add(0);
			cero.add(0);
			cero.add(0);
			k.add("p", cero);
			k.add("r", cero);
			l.add(k);
			c.add("camara", l);
			for (String s : new String[] {"pulso", "golpes"}) {
				if (o.has(s)) {
					c.add(s, o.get(s));
				}
			}
			temblor = new Camara(c);
		}
		Camara.Vista v = temblor.en(t, 1);
		v.libre = false;
		v.fov = o.has("fov") ? o.get("fov").getAsFloat() : 0;
		return v;
	}

	private static Camara temblor;
	private static String destino;

	/** Cuando la imagen ya está dibujada y todavía no se ha enseñado. */
	public static void despues(Minecraft mc) {
		if (fase != Fase.RUEDA || !Reloj.manual()) {
			return;
		}
		try {
			if (n >= toma.previos && n < toma.total()) {
				grabador.capturar(mc.gameRenderer.mainRenderTarget());
				if ((n - toma.previos) % toma.muestras == 0) {
					var c = mc.gameRenderer.mainCamera();
					hojaCamara.printf(Locale.ROOT, "%.5f,%.5f,%.4f,%.4f,%.4f,%.3f,%.3f,%.3f,%.3f%n", video, juegoAntes, c.position().x, c.position().y, c.position().z, c.yRot(), c.xRot(), c.getFov(), vista == null ? 0 : vista.roll);
				}
			}
			n++;
		} catch (RuntimeException e) {
			LOG.error("No se pudo grabar el fotograma {}", n, e);
			decir("ERROR " + e);
			abortar(mc);
		}
	}

	private static void acabar(Minecraft mc) throws Exception {
		grabador.cerrar();
		grabador = null;
		Sonidos.hoja.close();
		Sonidos.hoja = null;
		hojaCamara.close();
		Reloj.soltar();
		Jugador.soltarTodo(mc);
		ENLACE.pedir("soltar", "");
		ENLACE.pedir("corten", "");
		decir(String.format(Locale.ROOT, "toma %s: %d fotogramas en %.1f s", toma.id, toma.fotogramas, (System.currentTimeMillis() - empezo) / 1000.0));
		toma = null;
		jugador = null;
		fase = Fase.LIBRE;
		Mallas.quitar(mc);
		Cosas.quitar(mc);
	}
}
