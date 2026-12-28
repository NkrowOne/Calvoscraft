package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Cuenta en Discord lo que pasa en el servidor, por webhook (variable DISCORD_WEBHOOK_URL).
 * Sin la variable no hace nada. Los envíos van en un hilo aparte y en orden.
 */
public final class Discord {
	private static final String ICONO = "https://calvos.gg/invite-assets/logo.png";
	private static final String IVY = "https://calvos.gg/invite-assets/ivy.png";
	private static URI webhook;
	private static ExecutorService cola;
	private static HttpClient http;

	private Discord() {
	}

	public static void registrar() {
		String url = System.getenv("DISCORD_WEBHOOK_URL");
		if (url == null || url.isBlank()) {
			CalvosCraft.LOG.info("Discord: sin DISCORD_WEBHOOK_URL, no se envía nada");
			return;
		}
		webhook = URI.create(url.trim());
		http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		cola = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("calvoscraft-discord").factory());
		ServerMessageEvents.CHAT_MESSAGE.register((mensaje, autor, tipo) -> enviar(autor.getGameProfile().name(), ICONO, mensaje.signedContent()));
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			if (victima instanceof ServerPlayer v) {
				ivy("☠️ " + fuente.getLocalizedDeathMessage(v).getString());
			}
		});
	}

	public static void ivy(String texto) {
		enviar("CalvosCraft", IVY, texto);
	}

	private static void enviar(String nombre, String avatar, String texto) {
		if (webhook == null || texto.isBlank()) {
			return;
		}
		JsonObject cuerpo = new JsonObject();
		// Discord rechaza los webhooks cuyo nombre contiene «discord».
		cuerpo.addProperty("username", nombre.toLowerCase().contains("discord") ? "Jugador" : nombre);
		cuerpo.addProperty("avatar_url", avatar);
		cuerpo.addProperty("content", texto.length() > 1900 ? texto.substring(0, 1900) + "…" : texto);
		// Nadie puede mencionar a @everyone desde el chat del juego.
		JsonObject menciones = new JsonObject();
		menciones.add("parse", new JsonArray());
		cuerpo.add("allowed_mentions", menciones);
		String json = cuerpo.toString();
		cola.execute(() -> publicar(json, 3));
	}

	private static void publicar(String json, int intentos) {
		try {
			HttpRequest peticion = HttpRequest.newBuilder(webhook)
				.timeout(Duration.ofSeconds(10))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.build();
			HttpResponse<String> r = http.send(peticion, HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 429 && intentos > 1) {
				double espera = r.headers().firstValue("Retry-After").map(Double::parseDouble).orElse(2.0);
				Thread.sleep((long) (Math.min(espera, 30) * 1000));
				publicar(json, intentos - 1);
			} else if (r.statusCode() >= 300) {
				CalvosCraft.LOG.warn("Discord ha respondido {} al webhook", r.statusCode());
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			// Sin la URL en el registro: quien la tenga puede escribir en el canal.
			CalvosCraft.LOG.warn("No se ha podido avisar a Discord: {}", e.getClass().getSimpleName());
		}
	}

	public static void cerrar() {
		if (cola == null) {
			return;
		}
		cola.shutdown();
		try {
			cola.awaitTermination(5, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
