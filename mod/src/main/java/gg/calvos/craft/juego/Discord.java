package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Puente con Discord: envía lo que ocurre en el servidor (por webhook o bot) y trae al juego lo que se escribe en el canal.
 * Sin las variables de entorno correspondientes no hace nada. Nunca vuelca claves ni direcciones secretas en el registro.
 */
public final class Discord {
	private static final String ICONO = "https://calvos.gg/invite-assets/logo.png";
	private static final String IVY = "https://calvos.gg/invite-assets/ivy.png";
	private static final String AGENTE = "CalvosCraft (https://calvos.gg, 1.0)";

	private static URI webhook;
	private static String canalMensajesUrl;
	private static String botToken;
	private static ExecutorService cola;
	private static ScheduledExecutorService puente;
	private static HttpClient http;

	private static boolean iniciado;
	private static String ultimoId;
	private static int ultimoAvisoLectura;

	private Discord() {
	}

	public static void registrar() {
		String url = System.getenv("DISCORD_WEBHOOK_URL");
		if (url != null && !url.isBlank()) {
			webhook = URI.create(url.trim());
		}
		String token = System.getenv("DISCORD_BOT_TOKEN");
		String canal = System.getenv("DISCORD_CHANNEL_ID");
		if (token != null && !token.isBlank() && canal != null && !canal.isBlank()) {
			String api = System.getenv("DISCORD_API_URL");
			String base = (api == null || api.isBlank() ? "https://discord.com/api/v10" : api.trim()).replaceAll("/+$", "");
			botToken = token.trim();
			canalMensajesUrl = base + "/channels/" + canal.trim() + "/messages";
		}
		if (webhook == null && canalMensajesUrl == null) {
			CalvosCraft.LOG.info("Discord: sin DISCORD_WEBHOOK_URL ni DISCORD_BOT_TOKEN, no se envía nada");
			return;
		}
		http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		cola = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("calvoscraft-discord").factory());
		ServerMessageEvents.CHAT_MESSAGE.register((mensaje, autor, tipo) -> {
			if (Sesion.iniciada(autor)) {
				enviar(autor.getGameProfile().name(), ICONO, SitioCompartido.escrito(mensaje.signedContent()));
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victima, fuente) -> {
			if (victima instanceof ServerPlayer v) {
				ivy(Muertes.contar(v, fuente));
			}
		});
		if (canalMensajesUrl != null) {
			iniciado = false;
			ultimoId = null;
			ultimoAvisoLectura = 0;
			puente = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("calvoscraft-discord-puente").factory());
			puente.scheduleWithFixedDelay(Discord::leerCanal, 2, 3, TimeUnit.SECONDS);
		}
	}

	public static void ivy(String texto) {
		enviar("CalvosCraft", IVY, texto);
	}

	public static void comoIvy(String texto) {
		enviar("Ivy", IVY, texto);
	}

	private static void enviar(String nombre, String avatar, String texto) {
		if (cola == null || texto == null || texto.isBlank()) {
			return;
		}
		JsonObject cuerpo = new JsonObject();
		JsonObject menciones = new JsonObject();
		menciones.add("parse", new JsonArray());
		cuerpo.add("allowed_mentions", menciones);

		URI destino;
		boolean usarBot = webhook == null;
		if (!usarBot) {
			destino = webhook;
			// Discord rechaza los webhooks cuyo nombre contiene «discord».
			cuerpo.addProperty("username", nombre.toLowerCase(Locale.ROOT).contains("discord") ? "Jugador" : nombre);
			cuerpo.addProperty("avatar_url", avatar);
			cuerpo.addProperty("content", recortar(texto, 1900));
		} else {
			if (canalMensajesUrl == null) {
				return;
			}
			destino = URI.create(canalMensajesUrl);
			String formateado = "CalvosCraft".equals(nombre) || "Ivy".equals(nombre) ? texto : "**" + nombre + "** » " + texto;
			cuerpo.addProperty("content", recortar(formateado, 1900));
		}
		String json = cuerpo.toString();
		cola.execute(() -> publicar(destino, usarBot, json, 3));
	}

	private static void publicar(URI destino, boolean usarBot, String json, int intentos) {
		try {
			HttpRequest.Builder b = HttpRequest.newBuilder(destino)
				.timeout(Duration.ofSeconds(10))
				.header("Content-Type", "application/json")
				.header("User-Agent", AGENTE)
				.POST(HttpRequest.BodyPublishers.ofString(json));
			if (usarBot) {
				b.header("Authorization", "Bot " + botToken);
			}
			HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 429 && intentos > 1) {
				double espera = r.headers().firstValue("Retry-After").map(Discord::numeroSeguro).orElse(2.0);
				Thread.sleep((long) (Math.min(espera, 30) * 1000));
				publicar(destino, usarBot, json, intentos - 1);
			} else if (r.statusCode() >= 300) {
				CalvosCraft.LOG.warn("Discord ha respondido {} al enviar mensaje", r.statusCode());
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			CalvosCraft.LOG.warn("No se ha podido avisar a Discord: {}", e.getClass().getSimpleName());
		}
	}

	// --- Puente entrante desde Discord ---------------------------------------------------------------

	private static void leerCanal() {
		try {
			String consulta = !iniciado ? "?limit=1" : "?limit=10" + (ultimoId != null ? "&after=" + ultimoId : "");
			HttpRequest peticion = HttpRequest.newBuilder(URI.create(canalMensajesUrl + consulta))
				.timeout(Duration.ofSeconds(8))
				.header("Authorization", "Bot " + botToken)
				.header("User-Agent", AGENTE)
				.GET()
				.build();
			HttpResponse<String> r = http.send(peticion, HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) {
				if (r.statusCode() != 429 && r.statusCode() != ultimoAvisoLectura) {
					ultimoAvisoLectura = r.statusCode();
					CalvosCraft.LOG.warn("Discord ha respondido {} al leer el canal", r.statusCode());
				}
				return;
			}
			ultimoAvisoLectura = 0;
			JsonElement raiz = JsonParser.parseString(r.body());
			if (!raiz.isJsonArray()) {
				return;
			}
			JsonArray arr = raiz.getAsJsonArray();
			if (!iniciado) {
				for (JsonElement e : arr) {
					if (e.isJsonObject()) {
						String id = cadena(e.getAsJsonObject(), "id");
						if (id != null && (ultimoId == null || compararId(id, ultimoId) > 0)) {
							ultimoId = id;
						}
					}
				}
				iniciado = true;
				return;
			}
			if (arr.isEmpty()) {
				return;
			}
			List<JsonObject> ordenados = new ArrayList<>(arr.size());
			for (JsonElement e : arr) {
				if (e.isJsonObject()) {
					ordenados.add(e.getAsJsonObject());
				}
			}
			ordenados.sort((a, b) -> compararId(cadena(a, "id"), cadena(b, "id")));

			List<Component> paraJuego = new ArrayList<>();
			for (JsonObject m : ordenados) {
				String id = cadena(m, "id");
				if (id == null) {
					continue;
				}
				if (ultimoId != null && compararId(id, ultimoId) <= 0) {
					continue;
				}
				ultimoId = id;
				if (m.has("webhook_id") && !m.get("webhook_id").isJsonNull()) {
					continue;
				}
				JsonObject autorObj = m.has("author") && m.get("author").isJsonObject() ? m.getAsJsonObject("author") : null;
				if (autorObj == null || booleano(autorObj, "bot")) {
					continue;
				}
				String global = cadena(autorObj, "global_name");
				String usuario = cadena(autorObj, "username");
				String autor = (global != null && !global.isBlank() ? global : usuario != null && !usuario.isBlank() ? usuario : "Discord")
					.replace("§", "").trim();

				String crudo = cadena(m, "content");
				String limpio = crudo == null ? "" : recortar(crudo.replace("§", "").replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').trim(), 240);
				boolean adjuntos = m.has("attachments") && m.get("attachments").isJsonArray() && !m.getAsJsonArray("attachments").isEmpty();
				if (adjuntos) {
					limpio = limpio.isEmpty() ? "[archivo adjunto]" : limpio + " [adjunto]";
				}
				if (!limpio.isEmpty()) {
					paraJuego.add(Chat.habla(Chat.icono("discord", ""), Component.empty(), Component.literal(autor).withColor(0xAEB8FF), Component.literal(limpio)));
				}
			}
			MinecraftServer servidor = CalvosCraft.servidor();
			if (!paraJuego.isEmpty() && servidor != null) {
				servidor.execute(() -> {
					for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
						if (Sesion.iniciada(j)) {
							for (Component linea : paraJuego) {
								j.sendSystemMessage(linea);
							}
						}
					}
				});
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			if (ultimoAvisoLectura != -1) {
				ultimoAvisoLectura = -1;
				CalvosCraft.LOG.warn("No se ha podido leer Discord: {}", e.getClass().getSimpleName());
			}
		}
	}

	private static String recortar(String texto, int max) {
		return texto.length() > max ? texto.substring(0, max) + "…" : texto;
	}

	private static String cadena(JsonObject o, String clave) {
		return o.has(clave) && !o.get(clave).isJsonNull() ? o.get(clave).getAsString() : null;
	}

	private static boolean booleano(JsonObject o, String clave) {
		return o.has(clave) && !o.get(clave).isJsonNull() && o.get(clave).getAsBoolean();
	}

	private static double numeroSeguro(String s) {
		try {
			return Double.parseDouble(s);
		} catch (NumberFormatException e) {
			return 2.0;
		}
	}

	private static boolean soloDigitos(String s) {
		if (s.isEmpty()) {
			return false;
		}
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c < '0' || c > '9') {
				return false;
			}
		}
		return true;
	}

	private static int compararId(String a, String b) {
		if (a == null || b == null) {
			return a == null ? (b == null ? 0 : -1) : 1;
		}
		if (a.length() != b.length() && soloDigitos(a) && soloDigitos(b)) {
			return Integer.compare(a.length(), b.length());
		}
		return a.compareTo(b);
	}

	public static void cerrar() {
		if (puente != null) {
			puente.shutdownNow();
			puente = null;
		}
		if (cola == null) {
			return;
		}
		cola.shutdown();
		try {
			cola.awaitTermination(5, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		cola = null;
	}
}
