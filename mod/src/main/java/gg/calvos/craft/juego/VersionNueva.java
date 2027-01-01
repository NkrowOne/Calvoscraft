package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Si el servidor se detiene para poner una versión nueva. El alojamiento lo para igual cuando despliega que cuando solo lo reinicia, y no dice por qué.
 * Con cada versión se apunta, en su primer arranque, cómo está lo publicado; al parar se vuelve a mirar: si ha cambiado algo de lo que forma el juego, es una actualización.
 * Ante la duda (sin red, sin nada apuntado), no lo es: nunca se anuncia una que no existe.
 */
final class VersionNueva {
	private static final URI PUBLICADO = URI.create(System.getProperty("calvoscraft.publicado", "https://api.github.com/repos/NkrowOne/Calvoscraft/git/trees/main"));
	/** Lo que entra en la imagen del juego (Dockerfile). Un cambio en la web o en la documentación no es una versión nueva. */
	private static final Set<String> DEL_JUEGO = Set.of("Dockerfile", "assets", "despliegue", "mod", "mods", "servidor");
	private static final String VERSION = System.getProperty("calvoscraft.version", "pruebas");
	private static final Duration ESPERA = Duration.ofSeconds(3);
	private static final int OTRA_VEZ = 5;
	private static final Gson GSON = new Gson();

	/** Lo guarda Gson en world/calvoscraft/publicado.json. */
	private record Apunte(String version, String huella) {
	}

	private static volatile Apunte apunte;

	private VersionNueva() {
	}

	static void arrancar(MinecraftServer s) {
		Path archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/publicado.json");
		apunte = null;
		try {
			if (Files.exists(archivo)) {
				Apunte leido = GSON.fromJson(Files.readString(archivo), Apunte.class);
				apunte = leido != null && VERSION.equals(leido.version) && leido.huella != null ? leido : null;
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se puede leer qué versión hay publicada", e);
		}
		if (apunte == null) {
			apuntar(archivo, OTRA_VEZ);
		}
	}

	private static void apuntar(Path archivo, int intentos) {
		mirar().whenComplete((huella, fallo) -> {
			if (fallo != null) {
				if (intentos > 1) {
					CompletableFuture.delayedExecutor(1, TimeUnit.MINUTES).execute(() -> apuntar(archivo, intentos - 1));
				} else {
					CalvosCraft.LOG.info("No se sabe qué versión hay publicada: el próximo reinicio se anunciará como un reinicio normal");
				}
				return;
			}
			apunte = new Apunte(VERSION, huella);
			try {
				Files.createDirectories(archivo.getParent());
				Files.writeString(archivo, GSON.toJson(apunte));
			} catch (IOException e) {
				CalvosCraft.LOG.warn("No se puede guardar qué versión hay publicada", e);
			}
		});
	}

	/** Contesta en unos segundos como mucho, y nunca con un error. */
	static CompletableFuture<Boolean> hay() {
		Apunte a = apunte;
		return a == null ? CompletableFuture.completedFuture(false) : mirar().handle((huella, fallo) -> fallo == null && !huella.equals(a.huella));
	}

	private static CompletableFuture<String> mirar() {
		HttpClient http = HttpClient.newBuilder().connectTimeout(ESPERA).build();
		HttpRequest pregunta = HttpRequest.newBuilder(PUBLICADO).timeout(ESPERA).header("Accept", "application/vnd.github+json").header("User-Agent", "servidor-de-juego").build();
		return http.sendAsync(pregunta, HttpResponse.BodyHandlers.ofString()).orTimeout(ESPERA.toMillis(), TimeUnit.MILLISECONDS).thenApply(r -> {
			if (r.statusCode() != 200) {
				throw new IllegalStateException("Respuesta " + r.statusCode());
			}
			TreeMap<String, String> partes = new TreeMap<>();
			for (JsonElement e : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("tree")) {
				JsonObject o = e.getAsJsonObject();
				if (DEL_JUEGO.contains(o.get("path").getAsString())) {
					partes.put(o.get("path").getAsString(), o.get("sha").getAsString());
				}
			}
			if (partes.isEmpty()) {
				throw new IllegalStateException("Sin nada del juego");
			}
			return partes.toString();
		}).whenComplete((nada, fallo) -> http.shutdown());
	}
}
