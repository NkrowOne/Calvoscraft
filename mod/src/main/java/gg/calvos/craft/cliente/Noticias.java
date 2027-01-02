package gg.calvos.craft.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Lo que trae la actualización que está llegando, para contarlo mientras se espera (EsperaPropia). El juego instalado aún no lo sabe:
 * se lee de las novedades del launcher, que se publican justo antes. Si no hay nada más nuevo que lo instalado, no se cuenta nada.
 */
final class Noticias {
	private static final URI PUBLICADAS = URI.create(System.getProperty("calvoscraft.noticias", "https://raw.githubusercontent.com/NkrowOne/CalvosCraft-Launcher/main/public/novedades.json"));
	private static final Duration ESPERA = Duration.ofSeconds(8);
	/** Lo que cabe en una línea. */
	private static final int LETRAS = 92;

	private Noticias() {
	}

	/** Título y frase de cada una. Nunca falla: sin conexión, vacío. */
	static CompletableFuture<List<String[]>> pedir() {
		HttpClient http = HttpClient.newBuilder().connectTimeout(ESPERA).build();
		return http.sendAsync(HttpRequest.newBuilder(PUBLICADAS).timeout(ESPERA).build(), HttpResponse.BodyHandlers.ofString())
			.thenApply(r -> r.statusCode() == 200 ? leer(JsonParser.parseString(r.body()).getAsJsonArray()) : List.<String[]>of())
			.exceptionally(e -> {
				CalvosCraft.LOG.info("No se han podido leer las novedades: {}", e.getClass().getSimpleName());
				return List.of();
			}).whenComplete((l, e) -> http.shutdown());
	}

	private static List<String[]> leer(JsonArray todas) {
		JsonObject ultima = todas.get(0).getAsJsonObject();
		if (ultima.get("id").getAsString().equals(Boceto.json("novedades.json").getAsJsonArray("actualizaciones").get(0).getAsJsonObject().get("id").getAsString())) {
			return List.of();
		}
		List<String[]> l = new ArrayList<>();
		for (JsonElement e : ultima.getAsJsonArray("sections")) {
			JsonObject apartado = e.getAsJsonObject();
			// La frase que lo presenta, si cabe entera: las siguientes, sueltas, no se entienden.
			String frase = apartado.getAsJsonArray("items").get(0).getAsString().replace("`", "").split("(?<=[.!?]) ")[0];
			if (frase.length() <= LETRAS) {
				l.add(new String[]{"Novedad: " + apartado.get("title").getAsString(), frase});
			}
		}
		return l;
	}
}
