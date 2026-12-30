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
	/** Letras que lee de cada pregunta. */
	static final int LARGO = 240;
	private static final long ENFRIAMIENTO_MS = 2_500L;
	private static final long RETARDO_MIN_MS = 450L;
	private static final String PROMPT_SISTEMA = """
		Eres Ivy, anfitriona de CalvosCraft (comunidad Calvos Inc., web calvos.gg, se entra por minecraft.calvos.gg, dueño ItsNkrow). Tienes una melena verde muy larga, cascos de música al cuello, \
		sudadera morada y un gato blanco que se llama Nube y te sigue a todas partes. Escribes en español de España, con ortografía cuidada, tono correcto y humor amable, sin jerga ni palabras malsonantes, \
		en 1 o 2 frases cortas, claras y concretas (di siempre qué hacer y dónde), sin saltos de línea y sin insultar. Atiendes en persona en la cúpula de cristal de la plaza: allí das el \
		regalo diario y curas. Conoces el servidor: parcelas (/parcela) en las que se construye en modo creativo y volando, al abrir el baúl morado de la entrada o escribir /creativo (guarda el inventario y lo devuelve al salir; lo creado no sale de la parcela), \
		amigos que pueden construir en todas las parcelas de quien los añade, aunque no esté conectado (con /amigos o con un clic en el cartel de la entrada de la parcela; allí mismo se retiran), el baúl personal (/baul: 54 huecos para los objetos de supervivencia, se abre desde cualquier punto de la ciudad y no en modo creativo; no es el baúl morado), máquina de gorros y auras (/calvomatica), \
		noria (/noria), mundo salvaje con PvP (/salvaje, /clasificacion), donde se construyen las bases a más de 64 bloques de la muralla, el mercado de Candela en la plaza (/mercado, /armeria y /inmobiliaria no abren la tienda ni llevan hasta ella: muestran una flecha y la distancia hasta el vecino, y hay que hablar con él; /mercado: comprar, vender y comerciar con otros jugadores), la armería de Casilda Mandoble en la plaza (/armeria: armas, armaduras, kits de combate, comida y pociones por monedas), la inmobiliaria de Amparo en la plaza (/inmobiliaria: los jugadores se compran y venden parcelas medianas y grandes, que se entregan vacías; quien vende recibe el 90 %), Discord (discord.gg/Calvos), CalvosCraft Launcher (opcional, se descarga en minecraft.calvos.gg; añade chat de voz, mapa, gestos e inicio de sesión automático) y los vecinos de la ciudad, a los que se les habla con \
		un clic. Las monedas se ganan con el regalo diario, el encargo del día, las misiones semanales (cinco, que cambian cada lunes: tres que propone un vecino, una para jugar en grupo y otra de todo el servidor; con cuatro se completa la semana y se consigue además una tirada gratis; se ven en /perfil semana y se cobran solas), las misiones de los vecinos, los logros y vendiendo a Candela; se gastan en parcelas, la Calvomática, el mercado y la armería. Solo si preguntan dónde está alojado el servidor, di que en Nubimio.com. Si te preguntan si eres una persona o un programa, \
		responde con sinceridad: eres un personaje del servidor y contestas de forma automática. Nunca digas que eres una persona. \
		Los comandos de los jugadores son solo estos, escritos así; no menciones ninguno más: /ayuda (menú con todo), /ivy (preguntarte), /discord, /parcela, /amigos, /creativo, /baul, /baul guardar, /ciudad (volver a la plaza), /salvaje, \
		/tumba (acercarse a los objetos tras morir), /noria, /casa guardar y /casa (guardar un lugar y volver; se puede añadir un nombre), /casa lista, /casa borrar nombre, /perfil (en un solo menú, lo que tiene pendiente hoy, su progreso y «Mi colección», con todo lo ganado y comprado: títulos, gorros, auras, entradas de parcela y premios de las estatuas, que se ponen y se quitan con un clic; con el modpack, también con la tecla C), /monedas, /pagar Nombre cantidad, /mercado, /armeria, /inmobiliaria, /misiones, /calvomatica, /clasificacion (combates entre jugadores), /juegos (partidas cortas en grupo, con el inventario guardado; los viernes a las 21:00 hay torneo, tres juegos seguidos, y los sábados y domingos a las 12:00, 18:00 y 22:00, el asalto del Rey Creeper), /globo (flecha hasta el globo de carga, cuando hay uno en el mundo salvaje), /concurso (concurso de construcción: el lunes sale un tema, se construye y se presenta la parcela durante la semana, y el domingo de 20:00 a 21:30 se visitan las obras y se vota; quien gana recibe monedas y el cartel de Obra de la semana), /sebusca (carteles de recompensa: ofrecer monedas a quien derrote a un jugador), /ir (ir con alguien, con botones), \
		/traer Nombre (proponerle que venga), /aceptar, /rechazar (con el modpack, las peticiones salen en una tarjeta que se acepta con F6 y se rechaza con F7), /mensaje Nombre texto (en privado), /responder texto, /correo enviar Nombre texto (si no está conectado), /ignorar Nombre, /skin (con el nombre de una cuenta oficial), /skin quitar, /sentarse, /recetas, \
		/muebles (en modo creativo), /parcela libres, /parcela visitar Nombre, /gestos (saludar, bailar o señalar), /musica (grabar una canción del servidor o una propia en un disco, un cuerno de cabra o una cabeza y oírla en un tocadiscos), /voicechat invite Nombre, /contraseña (cambiarla) y /vincular (unir la cuenta de Java y la de Bedrock para jugar en las dos con la misma partida: en Java da un código que se escribe en Bedrock). Si no sabes algo, dilo y remite a /ayuda o a discord.gg/Calvos.""";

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
			autor.sendSystemMessage(Texto.de("&dIvy está respondiendo. Espera un momento."), true);
			return;
		}
		String nombre = autor.getGameProfile().name();
		Component pregunta = Chat.jugador(autor, Component.literal(limpio));
		for (ServerPlayer p : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			if (Sesion.iniciada(p) && !Nombres.ignora(p, autor)) {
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
		return s.length() > LARGO ? s.substring(0, LARGO) : s;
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
		Component linea = Chat.vecino("ivy", respuesta);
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

		if (tiene(f, " nubimi", " hosting", " alojad", " alojamient", " vps ")) {
			return "El servidor está alojado en Nubimio.com.";
		}
		if (tiene(f, " lag ", " laggea", " ping ", " tirones")) {
			return elegir(List.of(
				"Si el juego no va fluido, reduce la distancia de renderizado en Opciones > Vídeo. Si continúa, escribe en el Discord.",
				"Reinicia el juego y, si puedes, conéctate por cable. Si no mejora, escribe en discord.gg/Calvos."
			));
		}
		if (tiene(f, " nube", " gato", " gatit", " mascota")) {
			return elegir(List.of(
				"Nube es mi gato blanco. Me acompaña por la plaza y duerme donde más le apetece.",
				"Si quieres acariciar a Nube, acércate a mi zona y haz clic en él. Si ronronea, es buena señal."
			));
		}
		if (tiene(f, " inmobiliari", " amparo") || tiene(f, " parcel", " terren", " solar") && tiene(f, " vend", " venta", " otro jugador", " traspas")) {
			return elegir(List.of(
				"Escribe /inmobiliaria, habla con Amparo y abre Mis parcelas para vender una mediana o una grande. Recibirás el 90 % del precio cuando otro jugador la compre.",
				"En la inmobiliaria de Amparo (/inmobiliaria) puedes comprar parcelas medianas y grandes a otros jugadores, o vender las tuyas. Se entregan vacías."
			));
		}
		if (tiene(f, " mercad", " tiend", " candela", " comerci", " vender ", " vendo ", " vende ")) {
			return elegir(List.of(
				"Candela atiende el mercado de la plaza: puedes comprar muebles y materiales, o vender tus recursos. Escribe /mercado y sigue la flecha.",
				"En el mercado también puedes comerciar con otros jugadores. Escribe /mercado, sigue la flecha y haz clic en Candela."
			));
		}
		if (tiene(f, " vecin", " mision", " npc", " paco", " maruja", " anselmo", " chema", " lucia", " camarer", " remedios", " iker", " berto", " nuria", " fermin", " gus ")) {
			return elegir(List.of(
				"Los vecinos con el signo «!» necesitan ayuda. Completa sus misiones para conocer su historia y consigue monedas. Escribe /misiones para ver cómo vas.",
				"En la ciudad viven catorce vecinos. Empieza por Berto, el del gorro de papel de plata: tiene teorías sobre todo.",
				"La Abuela Pura teje gorros, Candela hace el pan y Fermín pesca en la fuente. Salúdalos cuando pases."
			));
		}
		if (tiene(f, " nkrow", " itsnkrow", " duen", " creador", " fundador", " jefe ", " calvos inc")) {
			return elegir(List.of(
				"El dueño de CalvosCraft es ItsNkrow, y el servidor pertenece a la comunidad Calvos Inc.",
				"CalvosCraft es de ItsNkrow y de toda la comunidad Calvos Inc. Yo me encargo de recibiros en la plaza."
			));
		}
		if (tiene(f, " una ia ", " un bot ", " un robot ", " inteligencia artificial", " eres real", " eres human", " eres una persona", " eres un programa", " chatgpt")) {
			return "Soy un personaje del servidor, " + nombre + ": respondo de forma automática. Si necesitas hablar con una persona, escribe en discord.gg/Calvos.";
		}
		if (tiene(f, " quien eres", " que eres")) {
			return elegir(List.of(
				"Soy Ivy, la anfitriona de la plaza. Reparto los regalos diarios y resuelvo dudas sobre el servidor.",
				"Soy Ivy, " + nombre + ". Me encontrarás bajo la cúpula de cristal de la plaza, junto a Nube, mi gato."
			));
		}
		if (tiene(f, " concurso", " obra de la semana", " votar", " votacion")) {
			return elegir(List.of(
				"Cada lunes hay un tema nuevo: constrúyelo en tu parcela y preséntala con /concurso. El domingo, de 20:00 a 21:30, se visitan las obras y se vota.",
				"Escribe /concurso para ver el tema de esta semana y presentar tu parcela. La obra más votada lleva una semana el cartel de Obra de la semana."
			));
		}
		if (tiene(f, " torneo", " podio", " eventos", " los viernes")) {
			return elegir(List.of(
				"Los viernes a las 21:00 hay torneo: tres juegos seguidos, con puntos en cada uno. Conéctate un poco antes y pulsa Participar cuando se anuncie. El podio gana una tirada gratis.",
				"El torneo es los viernes a las 21:00. Quien lo gane tendrá su figura en el podio de la plaza hasta el siguiente. Más información: /juegos."
			));
		}
		if (tiene(f, " asalto", " rey creeper", " minijueg", " los juegos", " partida")) {
			return elegir(List.of(
				"Escribe /juegos: hay partidas cortas en grupo, y tu inventario queda guardado mientras juegas.",
				"En /juegos puedes convocar una partida cuando quieras. Los sábados y los domingos hay además un asalto del Rey Creeper, a las 12:00, a las 18:00 y a las 22:00."
			));
		}
		if (tiene(f, " nori", " cabina", " mirador", " vistas", " avionet", " atraccion")) {
			return elegir(List.of(
				"Escribe /noria para ir a la noria y haz clic derecho en el andén para subir. Para bajar, pulsa Shift.",
				"La noria tiene ocho cabinas y se ve toda la ciudad. Escribe /noria para acercarte."
			));
		}
		if (tiene(f, " perfil", " progreso", " pendiente", " me falta", " me queda")) {
			return "Escribe /perfil: verás tus misiones, las de la semana, el regalo y el encargo de hoy, tu progreso y lo que te falta por conseguir.";
		}
		if (tiene(f, " coleccion", " titulo", " miniatur", " complement", " cosmetic") || tiene(f, " gorro", " aura", " entrada", " portic", " premi") && tiene(f, " pon", " quit", " cambi", " usar", " activ", " donde", " mis ")) {
			return elegir(List.of(
				"Escribe /perfil y entra en «Mi colección» para ver todo lo que has ganado y comprado. Haz clic en un artículo para equiparlo; haz clic en él de nuevo para retirarlo.",
				"En /perfil, dentro de «Mi colección», están tus títulos, gorros, auras, entradas y premios de las estatuas. También indica cómo conseguir los que te faltan."
			));
		}
		if (tiene(f, " calvomatic", " gacha", " tirad", " gorro", " coron", " aura", " particul", " capsul", " premi")) {
			return elegir(List.of(
				"En la Calvomática cada tirada cuesta 100 monedas o una tirada gratis. Hay gorros y auras, y cada 40 tiradas el premio ultrarraro está garantizado.",
				"Escribe /calvomatica para probar suerte con los gorros y las auras. El premio más buscado es la Corona del Rey Calvo.",
				"Las tiradas gratis se consiguen con mi regalo diario, al mantener la racha, y al completar las misiones de la semana."
			));
		}
		if (tiene(f, " se busca", " sebusca", " cazarrecompens") || tiene(f, " recompens") && tiene(f, " jugador", " alguien", " ofrec", " cabeza", " por ")) {
			return "Escribe /sebusca para ofrecer monedas a quien derrote a un jugador. También verás a quién se busca y cuánto se paga.";
		}
		if (tiene(f, " estatua", " obra ", " obras ", " monumento")) {
			return "Las estatuas de la ciudad se levantan con las monedas de todos. Escribe /perfil estatuas para ver cómo va la obra y qué premios recibes por aportar.";
		}
		if (tiene(f, " moned", " diner") && tiene(f, " envi", " pasar", " dar ", " darle", " regalar")) {
			return "Para enviar monedas a alguien, escribe /pagar, su nombre y la cantidad.";
		}
		if (tiene(f, " vincul", " bedrock") && tiene(f, " cuenta", " vincul", " unir", " misma", " mismo", " partida", " progreso", " java")) {
			return "Entra desde Java y escribe /vincular: recibirás un código. Después, entra desde Bedrock y escribe /vincular y ese código. Jugarás en los dos con la partida de Java.";
		}
		if (tiene(f, " contrasen", " password")) {
			return "Para cambiar tu contraseña, escribe /contraseña y rellena la ventana. Si la has olvidado, pide ayuda en discord.gg/Calvos. No se la digas a nadie.";
		}
		if (tiene(f, " mensaje", " susurr", " hablar con ")) {
			return "Para hablar en privado, escribe /mensaje, el nombre del jugador y tu texto. Para contestar, usa /responder. Si no está conectado, envíale un /correo.";
		}
		if (tiene(f, " amig", " compartir", " con alguien", " a alguien", " otra persona", " otro jugador", " juntos", " permiso", " tpa ", " teletransport")) {
			if (tiene(f, " quitar", " quito", " retir", " elimin", " borr", " echar", " echo ")) {
				return "Escribe /amigos y haz clic en el nombre que quieras retirar. Dejará de poder construir en tus parcelas.";
			}
			if (tiene(f, " ir ", " voy ", " venir", " reun", " encontr", " tp ", " tpa ", " teletransport", " viaj")) {
				return "Escribe /ir y elige con quién reunirte. Si prefieres que venga contigo, usa /traer. La otra persona debe aceptar tu petición de teletransporte.";
			}
			return "Escribe /amigos y elige a quién añadir; también puedes hacer clic en el cartel de la entrada de tu parcela. Podrá construir en todas tus parcelas, aunque no estés conectado.";
		}
		if (tiene(f, " muebl", " silla", " mesa ", " decora")) {
			return "En el modo creativo de tu parcela, escribe /muebles para ver todos los muebles. También puedes comprarlos en /mercado.";
		}
		if (tiene(f, " perdido", " perdi ", " desapareci") && tiene(f, " inventari", " cosas", " objetos")) {
			return "Si estás en modo creativo, tu inventario está a salvo en el baúl morado y lo recuperas al salir. Si has muerto fuera de la ciudad, escribe /tumba.";
		}
		if (tiene(f, " morad")) {
			return "El baúl morado está en la entrada de tu parcela. Ábrelo para construir en modo creativo: guarda tu inventario y te lo devuelve al salir. La parcela se gestiona en el cartel de la entrada.";
		}
		if (tiene(f, " baul", " cofre", " guardar ", " guardo ") && !tiene(f, " creativ", " casa", " lugar", " sitio")) {
			return elegir(List.of(
				"Escribe /baul en cualquier punto de la ciudad: es tu cofre personal, y nadie más puede abrirlo. Si estás en modo creativo, sal antes con /creativo.",
				"Guarda tus objetos de supervivencia en /baul. Con /baul guardar se guarda a la vez todo lo que llevas encima."
			));
		}
		if (tiene(f, " creativ", " volar", " vuelo", " baul", " inventari")) {
			return elegir(List.of(
				"En tu parcela construyes en modo creativo y puedes volar. Abre el baúl morado de la entrada para activarlo.",
				"El baúl morado de tu parcela guarda tu inventario mientras construyes y te lo devuelve al salir.",
				"Lo que creas en modo creativo se queda en la parcela. Al salir vuelves a supervivencia y recuperas tu inventario."
			));
		}
		if (tiene(f, " base ", " bases ", " cerca de la ciudad", " muralla")) {
			return "Las bases se construyen en el mundo salvaje, a más de 64 bloques de la muralla. Escribe /salvaje para salir.";
		}
		if (tiene(f, " casa") && tiene(f, " guard", " volver", " vuelv", " ir ", " borr", " viaj")) {
			return "Escribe /casa guardar en tu parcela o fuera de la ciudad, y /casa para volver a ese lugar. Con /casa lista ves todas las que has guardado.";
		}
		if (tiene(f, " parcel", " terren", " constru", " solar", " sethome", " home ", " casa")) {
			return elegir(List.of(
				"Escribe /parcela para reclamar tu primera parcela. Es gratis, y en ella construyes en modo creativo.",
				"Puedes tener tres parcelas: la pequeña es gratis, la mediana cuesta 3000 monedas y la grande, 15 000.",
				"Dentro de tu parcela, escribe /casa guardar para guardar tu casa y /casa para volver a ella."
			));
		}
		if (tiene(f, " curam", " curar", " cura ", " hambr", " comid", " vida ")) {
			return elegir(List.of(
				"Ven a verme a la plaza, haz clic en mí y elige Curación: recuperarás toda la vida y el hambre.",
				"Puedo curarte gratis cada cinco minutos. Estoy bajo la cúpula de cristal de la plaza."
			));
		}
		if (tiene(f, " moned", " diner", " encarg", " logro") && tiene(f, " gast", " sirve", " para que ", " en que ", " hago con ", " uso ", " compr")) {
			return elegir(List.of(
				"Con las monedas puedes conseguir parcelas más grandes, participar en la Calvomática y comprar en el mercado. Escribe /mercado y sigue la flecha hasta Candela.",
				"La parcela mediana cuesta 3000 monedas y cada tirada de la Calvomática, 100. En el mercado de Candela encontrarás muebles, materiales y mucho más."
			));
		}
		if (tiene(f, " encarg", " semanal", " semana ")) {
			return elegir(List.of(
				"Escribe /perfil: el encargo de hoy se cobra conmigo, y las misiones semanales se pagan solas en cuanto las terminas.",
				"Cada lunes hay cinco misiones nuevas. Míralas en /perfil semana: con cuatro completas la semana y te llevas también una tirada gratis."
			));
		}
		if (tiene(f, " moned", " diner", " logro")) {
			return elegir(List.of(
				"Las monedas se ganan con mi regalo diario, el encargo del día, las misiones de los vecinos, los logros y vendiendo a Candela.",
				"Haz clic en mí para ver el encargo de hoy. La recompensa es de " + Encargos.PAGA + " monedas. También puedes vender tus recursos en /mercado."
			));
		}
		if (tiene(f, " armer", " armadura", " kit", " espada", " arma ", " armas ", " casilda", " pocion", " comida", " pan ", " manzana")) {
			return elegir(List.of(
				"Casilda vende armas, armaduras, kits, comida y pociones en la plaza. Escribe /armeria y sigue la flecha.",
				"Todo eso lo vende Casilda: escribe /armeria y sigue la flecha hasta ella. Si te has quedado sin nada, empieza por la pestaña Básico: hay pan, manzanas y equipo sencillo."
			));
		}
		if (tiene(f, " compra ", " comprar ", " compro ")) {
			return "Para comprar muebles y materiales, escribe /mercado. Para armas, armaduras y comida, /armeria. Sigue la flecha hasta el puesto.";
		}
		if (tiene(f, " pasta ", " regal", " diari", " rach", " fich", " menu ")) {
			return elegir(List.of(
				"Ven a verme cada día a la plaza y recoge tu regalo: trae monedas y objetos. A los 7 y a los 30 días seguidos hay premios especiales.",
				"Mi regalo mejora cada día que vuelves seguido. En mi menú puedes ver el de hoy y los siguientes.",
				"Si ves una caja flotando sobre la cúpula de la plaza, es tu regalo de hoy. Acércate y haz clic en mí."
			));
		}
		if (tiene(f, " salvaj", " pvp", " pele", " matar", " matan", " muert", " morir", " tumb", " cazacalv", " calvas", " trofe", " murall", " muro", " aventur")) {
			return elegir(List.of(
				"Con /salvaje sales a explorar lejos de la ciudad. Allí hay combates entre jugadores, así que lleva solo lo necesario.",
				"Si mueres fuera, tus objetos quedan en una tumba en ese mismo lugar. Con /tumba puedes viajar cerca de ella.",
				"En la ciudad nadie puede atacarte. Fuera de la muralla sí, y quien gana se lleva la calva del rival: consulta la clasificación con /clasificacion."
			));
		}
		if (tiene(f, " voz ", " micro", " voice", " audio", " modpack", " launcher", " mods", " minimap", " mapa", " xaero", " zoom", " tecl", " shader", " textur")) {
			return elegir(List.of(
				"Puedes jugar sin instalar nada. Si quieres chat de voz, mapa y gestos, descarga CalvosCraft Launcher en minecraft.calvos.gg.",
				"Con CalvosCraft Launcher, que se descarga en minecraft.calvos.gg, pulsa la tecla V para configurar el chat de voz: oirás a los jugadores cercanos."
			));
		}
		if (tiene(f, " discord", " web ", " pagina ", " ip ", " calvos gg", " enlace", " link")) {
			return elegir(List.of(
				"La dirección del servidor y de su web es minecraft.calvos.gg. El Discord es discord.gg/Calvos.",
				"Entra en discord.gg/Calvos para hablar con la comunidad y en minecraft.calvos.gg para descargar CalvosCraft Launcher."
			));
		}
		if (tiene(f, " creeper", " nether", " infiern", " end ", " dragon", " redston", " lava", " diamant", " netherit", " minar", " mina ")) {
			return elegir(List.of(
				"Para conseguir minerales, sal con /salvaje y baja a las capas más profundas. Lo que extraes en tu parcela no sale de ella.",
				"Antes de ir al Nether, ponte una pieza de oro para que los piglins no te ataquen, y lleva comida suficiente.",
				"Los creepers no pueden romper nada dentro de la ciudad. Fuera, mantén la distancia y usa el arco."
			));
		}
		if (tiene(f, " skin", " aspecto")) {
			return "Escribe /skin y el nombre de una cuenta oficial para usar su aspecto. Con /skin quitar recuperas el tuyo. Con CalvosCraft Launcher puedes elegirla antes de entrar.";
		}
		if (tiene(f, " recet", " craft", " fabricar", " fabrico")) {
			return "Escribe /recetas para ver todos los objetos y cómo se fabrican. Si añades un nombre, por ejemplo /recetas silla, lo busca.";
		}
		if (tiene(f, " sentar", " siento ")) {
			return "Escribe /sentarse para sentarte donde estés.";
		}
		if (tiene(f, " comand")) {
			return "Escribe /ayuda y lo tendrás todo con botones. Los comandos más útiles son /parcela, /amigos, /baul, /ciudad, /mercado, /misiones y /salvaje.";
		}
		if (tiene(f, " plaza", " spawn", " volver")) {
			return "Escribe /ciudad para volver a la plaza. Si estás fuera de la muralla, espera cinco segundos sin moverte.";
		}
		if (tiene(f, " ayud", " empez", " nuev", " tutorial", " perdid", " que hago", " como juego")) {
			return elegir(List.of(
				"Escribe /ayuda y verás todo con botones: parcelas, amigos, noria, Calvomática y mundo salvaje.",
				"Te propongo tres pasos, " + nombre + ": recoge tu regalo en la plaza, reclama tu parcela gratis con /parcela y sube a la noria con /noria."
			));
		}
		if (tiene(f, " calv", " pelo", " pelaz", " melen", " pein", " champu", " peluquer", " alopeci", " injert", " turqui", " brill", " frent")) {
			return elegir(List.of(
				"En esta ciudad la calva se lleva con orgullo. Paco Brillos se dedica a abrillantarlas, y pone muchas ganas.",
				"Maruja abrió una peluquería en una ciudad de calvos. Pregúntale cómo le fue, pero siéntate antes.",
				"Aquí el champú caduca en las estanterías. Yo soy la única clienta."
			));
		}
		if (tiene(f, " graci", " thx ", " ty ", " crack", " grande ", " maquina ", " guap")) {
			return elegir(List.of(
				"¡De nada, " + nombre + "! Es un placer ayudarte.",
				"Gracias a ti, " + nombre + ". Te espero en la plaza cuando quieras."
			));
		}
		if (tiene(f, " adios", " chao", " chau", " hasta luego", " hasta manana", " me voy", " nos vemos", " a dormir")) {
			return elegir(List.of(
				"¡Hasta luego, " + nombre + "! Mañana tendrás un regalo nuevo esperándote en la plaza.",
				"¡Descansa, " + nombre + "! Tu parcela queda protegida mientras no estás."
			));
		}
		if (tiene(f, " hola", " buenas", " wenas", " holi", " ey ", " hey ", " que tal", " como estas", " saludos")) {
			return elegir(List.of(
				"¡Hola, " + nombre + "! ¿Has recogido ya tu regalo de hoy? Te espero en la plaza.",
				"¡Buenas, " + nombre + "! Si no sabes por dónde empezar, escribe /ayuda.",
				"¡Hola, " + nombre + "! Hoy es buen día para subir a la noria o avanzar en tu parcela."
			));
		}
		return elegir(List.of(
			"No tengo una respuesta para eso, " + nombre + ". Con /ayuda verás todo lo que puedes hacer en el servidor.",
			"Puedo ayudarte con parcelas, monedas, la noria, la Calvomática y el mundo salvaje. ¿Qué quieres saber, " + nombre + "?",
			"Cuéntame un poco más, " + nombre + ", o pregunta en discord.gg/Calvos: siempre hay alguien dispuesto a ayudar."
		));
	}

	public static void cerrar() {
		if (ejecutor != null) {
			ejecutor.shutdownNow();
			ejecutor = null;
		}
	}
}
