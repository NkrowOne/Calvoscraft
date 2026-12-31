package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * La vía entre el juego e Ivy, el bot de Discord que lleva calvos.gg. Es una sola y siempre llama el juego: entrega avisos y recoge los cambios de
 * las cuentas vinculadas ({@link Vinculos}). La otra parte está en IA-Calva-Ivy, src/calvoscraft/central.js.
 * Se conecta una vez, con un código que da Ivy a un administrador ({@code /admin discord CÓDIGO}). Hasta entonces los avisos esperan guardados.
 */
public final class Central {
	private static final String WEB = direccion();
	private static final Gson GSON = new Gson();
	/** Cada cuánto se mira si hay algo que hacer y, sin nada que entregar, cada cuánto se pregunta: con alguien vinculando su cuenta, con jugadores y sin nadie. */
	private static final int CADA = 2;
	private static final long VINCULANDO = 4_000, JUGANDO = 60_000, VACIO = 300_000;
	private static final long[] ESPERAS = {5_000, 15_000, 60_000, 300_000};
	/** Los que se entregan de una vez, los que caben esperando y de cuántos se recuerda que ya se dieron. */
	private static final int JUNTOS = 50, CABEN = 1000, RECUERDA = 400;

	/** Lo guarda Gson en world/calvoscraft/ivy.json. */
	private static final class Estado {
		String clave;
		long cursor;
		List<Aviso> cola = new ArrayList<>();
		List<String> dados = new ArrayList<>();
	}

	private static final class Aviso {
		String id, tipo;
		JsonObject datos;
		long caduca;
	}

	private static final Object CERROJO = new Object();
	/** Lo que Ivy acaba de recibir y puede que aún no haya aplicado. */
	private static final List<Aviso> ENTREGADOS = new ArrayList<>();
	private static final long APLICAR = 3_000;
	private static Estado estado = new Estado();
	private static Path archivo;
	private static ScheduledExecutorService reloj;
	private static HttpClient http;
	private static boolean sinGuardar;
	private static volatile boolean jugadores;
	private static volatile long ultima, proxima, vinculando;
	private static int fallos;
	/** La última vez que Ivy contestó bien, y si ha dejado de aceptar la clave. */
	private static volatile long contacto;
	private static volatile boolean rechazada;

	private Central() {
	}

	private static String direccion() {
		String otra = System.getenv("IVY_URL");
		return (otra == null || otra.isBlank() ? "https://calvos.gg" : otra.trim()).replaceAll("/+$", "");
	}

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/ivy.json");
		estado = new Estado();
		try {
			if (Files.exists(archivo)) {
				Estado leido = GSON.fromJson(Files.readString(archivo), Estado.class);
				estado = leido != null ? leido : estado;
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede leer la conexión con Ivy", e);
		}
		ultima = proxima = vinculando = contacto = 0;
		fallos = 0;
		rechazada = false;
		http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		reloj = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("calvoscraft-ivy").factory());
		reloj.scheduleWithFixedDelay(Central::vuelta, 10, CADA, TimeUnit.SECONDS);
	}

	public static void tick(MinecraftServer s) {
		jugadores = s.getPlayerCount() > 0;
	}

	/** Al apagar: lo último que ha pasado sale ahora y lo que no se pueda entregar queda guardado. */
	public static void cerrar() {
		if (reloj == null) {
			return;
		}
		try {
			reloj.execute(Central::vuelta);
			reloj.shutdown();
			if (!reloj.awaitTermination(5, TimeUnit.SECONDS)) {
				reloj.shutdownNow();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RejectedExecutionException e) {
			// Ya estaba parado.
		}
		reloj = null;
		guardar();
	}

	/**
	 * Deja un aviso para Ivy. Vale desde cualquier hilo y aunque Ivy no conteste: se guarda y se repite hasta que lo reciba o caduque.
	 * @param tipo quién lo atiende allí (alRecibir)
	 * @param id el mismo id no se entrega dos veces
	 * @param caduca cuándo deja de tener sentido, en milisegundos desde 1970
	 */
	public static void avisar(String tipo, String id, JsonObject datos, long caduca) {
		Aviso a = new Aviso();
		a.id = id;
		a.tipo = tipo;
		a.datos = datos.deepCopy();
		a.caduca = caduca;
		synchronized (CERROJO) {
			if (estado.dados.contains(id) || estado.cola.stream().anyMatch(x -> x.id.equals(id))) {
				return;
			}
			estado.cola.add(a);
			while (estado.cola.size() > CABEN) {
				estado.cola.removeFirst();
			}
			sinGuardar = true;
		}
		pronto();
	}

	static boolean conectada() {
		synchronized (CERROJO) {
			return estado.clave != null && !rechazada;
		}
	}

	/** Cómo va, para el menú de administración. */
	static String comoVa() {
		int esperan;
		boolean clave;
		synchronized (CERROJO) {
			esperan = estado.cola.size();
			clave = estado.clave != null;
		}
		String como = !clave ? "&eSin conectar" : rechazada ? "&cIvy ya no acepta la conexión" : contacto == 0 ? "&eTodavía no ha contestado" : System.currentTimeMillis() - contacto > 2 * VACIO ? "&cNo contesta desde hace " + (System.currentTimeMillis() - contacto) / 60_000 + " minutos" : "&aConectada";
		return como + (esperan > 0 ? " &7· &f" + esperan + (esperan == 1 ? " aviso en espera" : " avisos en espera") : "");
	}

	/** Mientras alguien vincula su cuenta se pregunta más a menudo, para que lo vea al momento. */
	static void vinculando(long hasta) {
		vinculando = Math.max(vinculando, hasta);
	}

	/** Cambia el código de Ivy por la clave de este servidor. @param listo recibe lo que ha fallado, o null */
	static void emparejar(String codigo, Consumer<String> listo) {
		JsonObject c = new JsonObject();
		c.addProperty("codigo", codigo);
		llamar("emparejar", c, (que, r) -> {
			if (que == 200 && r.has("clave")) {
				synchronized (CERROJO) {
					estado.clave = r.get("clave").getAsString();
					estado.cursor = 0;
					sinGuardar = true;
				}
				rechazada = false;
				proxima = ultima = 0;
				fallos = 0;
				pronto();
				listo.accept(null);
			} else {
				listo.accept(que == 403 ? "Ese código no es correcto o ha caducado. Pide otro a Ivy en Discord, con !calvoscraft" : que == 429 ? "Demasiados intentos. Espera 10 minutos" : "Ivy no contesta. Inténtalo de nuevo dentro de unos minutos");
			}
		});
	}

	/** Pregunta algo a Ivy. La respuesta llega en el hilo del servidor: el código HTTP, o 0 si no ha contestado, y lo que diga. */
	static void llamar(String ruta, JsonObject cuerpo, BiConsumer<Integer, JsonObject> respuesta) {
		http.sendAsync(peticion(ruta, cuerpo), HttpResponse.BodyHandlers.ofString()).handle((r, fallo) -> {
			int que = fallo != null ? 0 : r.statusCode();
			JsonObject dice = fallo != null ? new JsonObject() : objeto(r.body());
			CalvosCraft.servidor().execute(() -> respuesta.accept(que, dice));
			return null;
		});
	}

	private static HttpRequest peticion(String ruta, JsonObject cuerpo) {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(WEB + "/api/calvoscraft/" + ruta)).timeout(Duration.ofSeconds(15))
			.header("Content-Type", "application/json").header("User-Agent", "CalvosCraft (https://calvos.gg, 1.0)")
			.POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(cuerpo)));
		synchronized (CERROJO) {
			if (estado.clave != null) {
				b.header("Authorization", "Bearer " + estado.clave);
			}
		}
		return b.build();
	}

	private static JsonObject objeto(String texto) {
		try {
			return JsonParser.parseString(texto).getAsJsonObject();
		} catch (RuntimeException e) {
			return new JsonObject();
		}
	}

	private static void pronto() {
		ScheduledExecutorService r = reloj;
		if (r != null) {
			try {
				r.execute(Central::vuelta);
			} catch (RejectedExecutionException e) {
				// Se está apagando: queda en la cola.
			}
		}
	}

	// --- En su propio hilo ----------------------------------------------------------------------------------

	private static void vuelta() {
		try {
			long ahora = System.currentTimeMillis();
			JsonObject cuerpo = new JsonObject();
			synchronized (CERROJO) {
				sinGuardar |= estado.cola.removeIf(a -> a.caduca <= ahora);
				boolean toca = !estado.cola.isEmpty() || ahora - ultima >= (vinculando > ahora ? VINCULANDO : jugadores ? JUGANDO : VACIO);
				if (estado.clave != null && toca && ahora >= proxima) {
					cuerpo.addProperty("cursor", estado.cursor);
					cuerpo.add("avisos", GSON.toJsonTree(estado.cola.subList(0, Math.min(JUNTOS, estado.cola.size()))));
				}
			}
			// Antes de salir: si el servidor se cae ahora, el aviso no se pierde.
			guardar();
			if (cuerpo.has("avisos")) {
				ultima = ahora;
				HttpResponse<String> r = http.send(peticion("sincronizar", cuerpo), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) {
					recibir(objeto(r.body()));
				} else {
					rechazada = r.statusCode() == 401;
					esperar("Ivy ha respondido " + r.statusCode());
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (IOException e) {
			esperar(e.getClass().getSimpleName());
		} catch (RuntimeException e) {
			CalvosCraft.LOG.error("La conexión con Ivy ha fallado", e);
			esperar(e.getClass().getSimpleName());
		}
	}

	private static void esperar(String porque) {
		if (fallos == 0) {
			CalvosCraft.LOG.warn("No se puede hablar con Ivy ({}). Se repite más tarde", porque);
		}
		proxima = System.currentTimeMillis() + ESPERAS[Math.min(fallos++, ESPERAS.length - 1)];
	}

	private static void recibir(JsonObject r) {
		if (fallos > 0) {
			CalvosCraft.LOG.info("Ivy vuelve a contestar");
		}
		fallos = 0;
		rechazada = false;
		contacto = System.currentTimeMillis();
		Set<String> recibidos = new HashSet<>();
		if (r.has("recibidos")) {
			r.getAsJsonArray("recibidos").forEach(x -> recibidos.add(x.getAsString()));
		}
		boolean quedan;
		synchronized (CERROJO) {
			for (Aviso a : estado.cola) {
				if (recibidos.contains(a.id) && a.tipo.startsWith("vinculo:")) {
					Aviso e = new Aviso();
					e.tipo = a.tipo;
					e.datos = a.datos;
					e.caduca = contacto + APLICAR;
					ENTREGADOS.add(e);
				}
			}
			if (estado.cola.removeIf(a -> recibidos.contains(a.id))) {
				estado.dados.addAll(recibidos);
				while (estado.dados.size() > RECUERDA) {
					estado.dados.removeFirst();
				}
				sinGuardar = true;
			}
			quedan = !estado.cola.isEmpty() && !recibidos.isEmpty();
		}
		JsonArray cambios = r.has("cambios") ? r.getAsJsonArray("cambios") : new JsonArray();
		if (!cambios.isEmpty()) {
			long cursor = r.get("cursor").getAsLong();
			boolean mas = r.has("mas") && r.get("mas").getAsBoolean();
			// El cursor avanza cuando ya están guardados: si el servidor se cae antes, se vuelven a pedir.
			CalvosCraft.servidor().execute(() -> {
				boolean falta = false;
				for (JsonElement x : cambios) {
					if (cambiando(x.getAsJsonObject().get("uuid").getAsString())) {
						falta = true;
					} else {
						Vinculos.sinRiesgo(() -> Vinculos.aplicar(x.getAsJsonObject()));
					}
				}
				if (falta) { // Sin avanzar el cursor, vuelven a llegar dentro de unos segundos, ya al día.
					vinculando(System.currentTimeMillis() + 5 * VINCULANDO);
					return;
				}
				synchronized (CERROJO) {
					estado.cursor = cursor;
					sinGuardar = true;
				}
				if (mas) {
					ultima = 0;
				}
				pronto();
			});
		}
		guardar();
		if (quedan) {
			pronto();
		}
	}

	/** El jugador acaba de cambiar su vínculo en el juego: hasta que Ivy lo aplique, lo que dice es lo de antes. */
	private static boolean cambiando(String uuid) {
		synchronized (CERROJO) {
			long ahora = System.currentTimeMillis();
			ENTREGADOS.removeIf(a -> a.caduca <= ahora);
			return Stream.concat(ENTREGADOS.stream(), estado.cola.stream()).anyMatch(a -> a.tipo.startsWith("vinculo:") && a.datos.toString().contains(uuid));
		}
	}

	private static void guardar() {
		String texto;
		synchronized (CERROJO) {
			if (!sinGuardar) {
				return;
			}
			sinGuardar = false;
			texto = GSON.toJson(estado);
		}
		try {
			Archivos.escribir(archivo, texto);
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se ha podido guardar la conexión con Ivy", e);
			synchronized (CERROJO) {
				sinGuardar = true;
			}
		}
	}
}
