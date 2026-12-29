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
import java.text.Normalizer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Conversación con Ivy en el chat del servidor, al mencionarla o con {@code /ivy}.
 * Si existe {@code IVY_API_URL} consulta un modelo externo; si no (o si falla), responde con su repertorio local.
 */
public final class IvyChat {
	private static final Pattern MENCION = Pattern.compile("(?i)(?:^|[^\\p{L}\\p{N}_])ivy(?:$|[^\\p{L}\\p{N}_])");
	private static final long ENFRIAMIENTO_MS = 2_500L;
	private static final long RETARDO_MIN_MS = 450L;
	private static final String PROMPT_SISTEMA = """
		Eres Ivy, anfitriona de CalvosCraft (comunidad Calvos Inc., web e IP calvos.gg, alojado por Nubimio.com, dueño ItsNkrow). \
		Respondes en español de España en 1 o 2 frases cortas, cercanas, útiles y con humor sobre calvos, sin saltos de línea. \
		Conoces bien el servidor: parcelas gratis y protegidas (/parcela y /parcela amigo añadir), regalo diario y cura (/menu o /regalo), \
		máquina de gorros y auras (/calvomatica), la noria panorámica (/noria), mundo salvaje con PvP y trofeos de calvas (/salvaje, /calvas) \
		y Discord (discord.gg/Calvos).""";

	private static final Map<UUID, Long> ULTIMA = new ConcurrentHashMap<>();
	private static final AtomicInteger GIRO = new AtomicInteger();

	private static URI apiUrl;
	private static String apiKey;
	private static String modelo;
	private static HttpClient http;
	private static ExecutorService ejecutor;

	private IvyChat() {
	}

	public static void registrar() {
		String url = System.getenv("IVY_API_URL");
		if (url != null && !url.isBlank()) {
			apiUrl = URI.create(url.trim());
			String clave = System.getenv("IVY_API_KEY");
			apiKey = clave == null || clave.isBlank() ? null : clave.trim();
			String mod = System.getenv("IVY_MODELO");
			modelo = mod == null || mod.isBlank() ? "gpt-4o-mini" : mod.trim();
			http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
		}
		ejecutor = Executors.newFixedThreadPool(2, Thread.ofPlatform().daemon().name("calvoscraft-ivy-", 1).factory());
		ServerMessageEvents.CHAT_MESSAGE.register((mensaje, autor, tipo) -> {
			if (!Sesion.iniciada(autor)) {
				return;
			}
			String texto = mensaje.signedContent();
			if (texto != null && MENCION.matcher(texto).find() && puedeHablar(autor.getUUID())) {
				encolar(autor.getGameProfile().name(), limpiarEntrada(texto));
			}
		});
	}

	public static void preguntar(ServerPlayer autor, String texto) {
		if (!Sesion.iniciada(autor)) {
			return;
		}
		String limpio = limpiarEntrada(texto);
		if (limpio.isEmpty()) {
			return;
		}
		if (!puedeHablar(autor.getUUID())) {
			autor.sendSystemMessage(Texto.de("&dIvy está pensando, espera un segundo"), true);
			return;
		}
		String nombre = autor.getGameProfile().name();
		Component pregunta = Texto.de("&b" + nombre + " &7→ &dIvy &8» &f" + limpio);
		for (ServerPlayer p : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			if (Sesion.iniciada(p)) {
				p.sendSystemMessage(pregunta);
			}
		}
		encolar(nombre, limpio);
	}

	private static boolean puedeHablar(UUID jugador) {
		long ahora = System.currentTimeMillis();
		Long antes = ULTIMA.get(jugador);
		if (antes != null && ahora - antes < ENFRIAMIENTO_MS) {
			return false;
		}
		ULTIMA.put(jugador, ahora);
		return true;
	}

	private static String limpiarEntrada(String texto) {
		if (texto == null) {
			return "";
		}
		String s = texto.replace("§", "").replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').trim();
		return s.length() > 240 ? s.substring(0, 240) : s;
	}

	private static void encolar(String nombre, String texto) {
		if (ejecutor == null || texto.isEmpty()) {
			return;
		}
		ejecutor.execute(() -> {
			long inicio = System.currentTimeMillis();
			String respuesta = apiUrl != null ? pedirApi(nombre, texto) : null;
			if (respuesta == null || respuesta.isBlank()) {
				respuesta = respuestaLocal(nombre, texto);
			}
			long espera = RETARDO_MIN_MS - (System.currentTimeMillis() - inicio);
			if (espera > 0) {
				try {
					Thread.sleep(espera);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				}
			}
			String finalRespuesta = respuesta;
			MinecraftServer s = CalvosCraft.servidor();
			if (s != null) {
				s.execute(() -> publicar(s, finalRespuesta));
			}
		});
	}

	private static void publicar(MinecraftServer servidor, String respuesta) {
		Component linea = Texto.de("&d&lIvy &8» &f" + respuesta);
		for (ServerPlayer p : servidor.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(p)) {
				p.sendSystemMessage(linea);
			}
		}
		Discord.comoIvy(respuesta);
	}

	private static String pedirApi(String nombre, String texto) {
		try {
			JsonObject cuerpo = new JsonObject();
			cuerpo.addProperty("model", modelo);
			JsonArray mensajes = new JsonArray();
			JsonObject sis = new JsonObject();
			sis.addProperty("role", "system");
			sis.addProperty("content", PROMPT_SISTEMA);
			mensajes.add(sis);
			JsonObject usr = new JsonObject();
			usr.addProperty("role", "user");
			usr.addProperty("content", nombre + ": " + texto);
			mensajes.add(usr);
			cuerpo.add("messages", mensajes);
			cuerpo.addProperty("max_tokens", 140);
			cuerpo.addProperty("temperature", 0.8);

			HttpRequest.Builder b = HttpRequest.newBuilder(apiUrl)
				.timeout(Duration.ofSeconds(6))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(cuerpo.toString()));
			if (apiKey != null) {
				b.header("Authorization", "Bearer " + apiKey);
			}
			HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() < 200 || r.statusCode() >= 300) {
				return null;
			}
			JsonElement raiz = JsonParser.parseString(r.body());
			if (!raiz.isJsonObject()) {
				return null;
			}
			return limpiarSalida(extraerTexto(raiz.getAsJsonObject()));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		} catch (Exception e) {
			return null;
		}
	}

	private static String extraerTexto(JsonObject o) {
		if (o.has("choices") && o.get("choices").isJsonArray()) {
			JsonArray c = o.getAsJsonArray("choices");
			if (!c.isEmpty() && c.get(0).isJsonObject()) {
				JsonObject primero = c.get(0).getAsJsonObject();
				if (primero.has("message") && primero.get("message").isJsonObject()) {
					JsonObject m = primero.getAsJsonObject("message");
					if (m.has("content") && !m.get("content").isJsonNull()) {
						return m.get("content").getAsString();
					}
				}
				if (primero.has("text") && !primero.get("text").isJsonNull()) {
					return primero.get("text").getAsString();
				}
			}
		}
		for (String clave : new String[] {"reply", "response", "text"}) {
			if (o.has(clave) && !o.get(clave).isJsonNull()) {
				return o.get(clave).getAsString();
			}
		}
		return null;
	}

	private static String limpiarSalida(String s) {
		if (s == null) {
			return null;
		}
		String limpio = s.replace("§", "").replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').trim();
		return limpio.length() > 300 ? limpio.substring(0, 300) + "…" : limpio;
	}

	// --- Modo local ----------------------------------------------------------------------------------

	private static String normalizar(String texto) {
		String sinTildes = Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
		return " " + sinTildes.replaceAll("[^a-z0-9]+", " ").trim() + " ";
	}

	private static boolean tiene(String frase, String... patrones) {
		for (String p : patrones) {
			if (frase.contains(p)) {
				return true;
			}
		}
		return false;
	}

	private static String elegir(List<String> frases) {
		int i = Math.floorMod(GIRO.getAndIncrement() + ThreadLocalRandom.current().nextInt(frases.size()), frases.size());
		return frases.get(i);
	}

	private static String respuestaLocal(String nombre, String texto) {
		String f = normalizar(texto);

		if (tiene(f, " nubimi", " host", " alojad", " vps ", " lag ", " ping ")) {
			return elegir(List.of(
				"estamos alojados por Nubimio.com, va más fino que una calva recién encerada",
				"el servidor corre en Nubimio.com: cero tirones y brillo a 20 ticks por segundo",
				"si va así de suave es cosa de Nubimio.com, que nos tiene el chiringuito a tope"
			));
		}
		if (tiene(f, " nkrow", " itsnkrow", " duen", " creador", " fundador", " jefe ", " calvos inc")) {
			return elegir(List.of(
				"el jefe del cotarro es ItsNkrow y esto es territorio oficial de Calvos Inc.",
				"CalvosCraft es de la comunidad Calvos Inc., con ItsNkrow al mando y yo poniendo orden en la plaza",
				"aquí manda ItsNkrow, aunque entre tú y yo quien reparte las monedas soy yo"
			));
		}
		if (tiene(f, " quien eres", " que eres", " eres una ia", " eres un bot")) {
			return elegir(List.of(
				"soy Ivy, anfitriona oficial de CalvosCraft y la única con pelazo en toda la ciudad",
				"soy Ivy, la IA de Calvos Inc.: reparto regalos en /menu, vigilo la plaza y vacilo gratis",
				"Ivy para servirte, " + nombre + ". Si necesitas parcela, monedas o charla, me tienes en la plaza"
			));
		}
		if (tiene(f, " nori", " cabina", " mirador", " vistas", " avionet", " atraccion")) {
			return elegir(List.of(
				"usa /noria o haz clic derecho en el andén para subir a una cabina; con Shift bajas cuando quieras",
				"desde arriba de /noria se ve toda la ciudad y la avioneta de calvos.gg, diez de diez",
				"la noria tiene 8 cabinas panorámicas: tira de /noria y disfruta las vistas sin despeinarte"
			));
		}
		if (tiene(f, " calvomatic", " gacha", " tirad", " gorro", " coron", " aura", " particul", " capsul", " premi")) {
			return elegir(List.of(
				"en /calvomatica tiras por 100 monedas o con fichas gratis: salen gorros, auras y a las 40 cae dorado seguro",
				"pásate por /calvomatica en la plaza; si te toca la Corona del Rey Calvo te hacemos la ola",
				"las auras y los gorros salen en /calvomatica, y en /menu te regalo monedas y fichas con la racha"
			));
		}
		if (tiene(f, " amig", " compartir")) {
			return elegir(List.of(
				"para construir a medias usa /parcela amigo añadir <nombre>, o dale al botón desde /ayuda",
				"tus amigos añadidos con /parcela amigo añadir pueden construir en todas tus parcelas contigo"
			));
		}
		if (tiene(f, " parcel", " terren", " constru", " solar", " sethome", " home ", " casa")) {
			return elegir(List.of(
				"escribe /parcela y te doy la primera pequeña gratis y protegida; luego puedes ahorrar para la mediana y la grande",
				"en tu /parcela nadie te rompe nada ni hay PvP, y puedes guardar tu casa con /sethome y volver con /home",
				"puedes tener hasta tres terrenos en la ciudad con /parcela, de arriba abajo hasta la roca madre"
			));
		}
		if (tiene(f, " curam", " curar", " cura ", " hambr", " comid", " vida ")) {
			return elegir(List.of(
				"abre /menu estando en la ciudad y dale a la manzana dorada: te dejo vida y hambre a tope",
				"en la ciudad te curo gratis cada 5 minutos desde /menu, pero fuera del muro te apañas tú"
			));
		}
		if (tiene(f, " moned", " diner", " pasta ", " regal", " diari", " rach", " fich", " menu")) {
			return elegir(List.of(
				"abre /menu o usa /regalo cada día: si mantienes la racha de 7 y 30 días caen diamantes, fichas y un buen pellizco",
				"las monedas se ganan entrando cada día en /menu, sin pagar un duro; también puedes mandar con /monedas enviar",
				"pásate por /menu que ahí tienes tu regalo diario, tus monedas y el contador de racha"
			));
		}
		if (tiene(f, " salvaj", " pvp", " pele", " matar", " matan", " muert", " morir", " tumb", " cazacalv", " calvas", " trofe", " murall", " muro", " aventur")) {
			return elegir(List.of(
				"con /salvaje sales lejos de la ciudad: ahí vale todo, hay PvP de 15 s sin huir y quien cae suelta su calva de trofeo",
				"dentro del muro paz total; fuera en /salvaje hay PvP, tumbas para tus cosas y ranking de peleas en /calvas",
				"si buscas acción o minar recursos, tira a /salvaje, pero ojo que si te pillan acabas en /calvas"
			));
		}
		if (tiene(f, " voz ", " micro", " voice", " audio", " modpack", " mods", " minimap", " mapa", " xaero", " zoom", " tecl", " shader", " textur")) {
			return elegir(List.of(
				"puedes entrar sin instalar nada, y si usas el modpack de calvos.gg tienes chat de voz por proximidad con la tecla V",
				"el minimapa va sin radar de jugadores para que el PvP sea limpio, y en calvos.gg tienes el modpack con voz y mejoras",
				"si llevas el modpack oficial pulsa V para el chat de voz; si vienes en vanilla puro, todo funciona igual de bien"
			));
		}
		if (tiene(f, " discord", " web ", " pagina ", " ip ", " calvos gg", " enlace", " link")) {
			return elegir(List.of(
				"la IP y la web son calvos.gg, el Discord es discord.gg/Calvos y nos aloja Nubimio.com",
				"vente al Discord en discord.gg/Calvos (/discord) y echa un ojo a calvos.gg para ver el mapa y el modpack",
				"apunta: calvos.gg para entrar, discord.gg/Calvos para la comunidad y /ayuda para tenerlo todo a mano"
			));
		}
		if (tiene(f, " creeper", " nether", " infiern", " end ", " dragon", " redston", " lava", " diamant", " netherit", " minar", " mina ")) {
			return elegir(List.of(
				"los creepers me dan estrés postraumático y el Nether ni te cuento; ve tú por /salvaje y me traes diamantes",
				"yo de pequeña perdí todo en lava y aún no lo he superado; si entiendes el redstone tienes +1000 de aura",
				"para minar diamantes o ir al Nether sal primero con /salvaje, que el suelo de la ciudad es sagrado"
			));
		}
		if (tiene(f, " ayud", " comand", " empez", " nuev", " tutorial", " perdid", " que hago", " como juego")) {
			return elegir(List.of(
				"abre /ayuda y lo ves todo en botones: /parcela para tu terreno, /menu para el regalo diario, /noria y /salvaje",
				"para empezar, " + nombre + ": pilla regalo en /menu, reclama terreno gratis con /parcela y date una vuelta en /noria",
				"tira de /ayuda cuando te pierdas: ahí tienes parcelas, amigos, Calvomática, noria, mundo salvaje y Discord"
			));
		}
		if (tiene(f, " calv", " pelo", " pelaz", " melen", " pein", " champu", " peluquer", " alopeci", " injert", " turqui", " brill", " frent")) {
			return elegir(List.of(
				"aquí no hay calvicie, hay aerodinámica avanzada; la peluquería de la plaza cerró el primer día",
				"¿viaje a Turquía? ni falta que hace, con lo que te ahorras en champú te compras la parcela grande",
				"cuidado con mirar de frente en la plaza a mediodía, que el reflejo de tantas calvas deslumbra",
				"en este servidor perder el pelo no es un problema, es literalmente el requisito de entrada"
			));
		}
		if (tiene(f, " graci", " thx ", " ty ", " crack", " grande ", " maquina ", " guap")) {
			return elegir(List.of(
				"de nada, " + nombre + ", para eso estoy en la plaza",
				"a ti, fiera. Ahora a dejar esa parcela fina",
				"nada, un placer. Si te toca algo dorado en /calvomatica acuérdate de mí"
			));
		}
		if (tiene(f, " adios", " chao", " chau", " hasta luego", " hasta manana", " me voy", " nos vemos", " a dormir")) {
			return elegir(List.of(
				"¡hasta luego, " + nombre + "! mañana te guardo el regalo diario en /menu",
				"descansa, " + nombre + ", que aquí te cuidamos la parcela",
				"¡nos vemos! no pierdas la racha de /menu eh"
			));
		}
		if (tiene(f, " hola", " buenas", " wenas", " holi", " ey ", " hey ", " que tal", " como estas", " saludos")) {
			return elegir(List.of(
				"¡buenas, " + nombre + "! ¿ya has recogido tu regalo de hoy en /menu?",
				"ey, " + nombre + ", todo en orden por la plaza. ¿Construimos en /parcela o subimos a /noria?",
				"¡hola, " + nombre + "! si vienes con ganas de lío tienes /salvaje, y si vienes de relax tira a /noria",
				"qué pasa, " + nombre + ". Todo tranquilo dentro del muro, como debe ser"
			));
		}
		return elegir(List.of(
			"dime, " + nombre + ": si buscas comandos abre /ayuda, y si quieres regalo diario pásate por /menu",
			"te leo, " + nombre + ". Por cierto, ¿has probado ya las vistas desde /noria o una tirada en /calvomatica?",
			"yo de la plaza no me muevo, pero tú tienes /parcela para construir tranquilo y /salvaje para darte de tortas",
			"cuenta, cuenta. Y si aún no tienes terreno, haz /parcela antes de que te quiten las más céntricas",
			"aquí sigo vigilando que nadie rompa una maceta en la plaza; cualquier duda dale a /ayuda"
		));
	}

	public static void cerrar() {
		if (ejecutor != null) {
			ejecutor.shutdownNow();
			ejecutor = null;
		}
	}
}
