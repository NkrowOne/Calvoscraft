package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Conversación con Ivy en el chat del servidor, al mencionarla, con {@code /ivy} o al contestarle justo después de que hable.
 * Lo que dice lo piensa la Ivy de Discord, a la que se llega por {@link Central}: allí está su carácter (src/calvoscraft/charla.js, en IA-Calva-Ivy)
 * y de aquí salen la conversación, cómo va la partida y la guía del servidor. Con {@code IVY_API_URL} se consulta en su lugar otro modelo.
 * Si no hay ninguno, o no contesta, responde con lo que sabe: ver {@link SaberIvy}.
 */
public final class IvyChat {
	private static final Pattern MENCION = Pattern.compile("(?i)(?:^|[^\\p{L}\\p{N}_])ivy(?:$|[^\\p{L}\\p{N}_])");
	/** Letras que lee de cada pregunta. */
	static final int LARGO = 240;
	private static final long ENFRIAMIENTO_MS = 2_500L;
	private static final long RETARDO_MIN_MS = 450L;
	/** Solo para {@code IVY_API_URL}: la Ivy de Discord ya trae el suyo. */
	private static final String CARACTER = """
		Eres Ivy, anfitriona de CalvosCraft. Tienes una melena verde muy larga, cascos de música al cuello, sudadera morada y un gato blanco que se llama Nube y te sigue a todas partes. \
		Escribes en español de España, con ortografía cuidada, lista, irónica y cálida: contestas a lo que te dicen de verdad y hablas de cualquier cosa, no solo del servidor. \
		En 1 o 2 frases, sin saltos de línea, sin palabras malsonantes y sin insultar. Si preguntan por el juego, di qué hacer y dónde. Si te preguntan si eres una persona o un programa, \
		responde con sinceridad: eres un personaje del servidor y contestas de forma automática. Nunca digas que eres una persona.

		""";
	private static final String PROMPT_SISTEMA = """
		CalvosCraft es el servidor de Minecraft de la comunidad Calvos Inc. (web calvos.gg, se entra por minecraft.calvos.gg, dueño ItsNkrow). Ivy atiende en persona en la cúpula de cristal de la plaza: allí da el regalo diario y cura. \
		Conoces el servidor: parcelas (/parcela) en las que se construye en modo creativo y volando, al abrir el baúl morado de la entrada o escribir /creativo (guarda el inventario y lo devuelve al salir; lo creado no sale de la parcela), \
		amigos (/amigos: se envía una solicitud y la otra persona la acepta; los amigos se ven en el mapa del modpack, reciben un aviso cuando el otro se conecta, se invitan a los juegos y se llaman por voz; /amigos mapa oculta a quien lo escribe; /amigos invitar: quien trae a alguien nuevo gana con él, cuando esa persona juega tres horas, 500 monedas cada uno, el título «Uña y carne» y un teléfono de lata a juego; al entrar, el nuevo debe decir quién le ha invitado), permisos para construir (/parcela permisos o un clic en el cartel de la entrada de la parcela: quien lo recibe, sea amigo o no, construye y abre cofres en todas las parcelas y bases de quien lo da, aunque no esté conectado; ser amigos no da permiso para construir), el baúl personal (/baul: 9 huecos para los objetos de supervivencia, ampliables con monedas a 18, 27, 54 y 108 con /baul ampliar, se abre desde cualquier punto de la ciudad y no en modo creativo; no es el baúl morado), máquina de gorros y auras (/calvomatica), \
		noria (/noria), el Party Club Sahur en el centro (la discoteca; /fiesta lleva una flecha hasta él: La Pista en el sótano, con música que se vota en la cabina y una camarera que sirve copas en la barra; coctelería en la primera planta; las copas cuestan 10 monedas en las dos; máquinas de baile y fotomatón en la segunda planta; y la sala VIP en la tercera, con piscina en la azotea, para quien compre el pase, que cuesta 2500 monedas y vale para siempre: bebidas gratis, botellas con bengalas en los reservados por 150 monedas y turnos de un minuto y medio para pinchar en la cabina), mundo salvaje con PvP (/salvaje, /clasificacion), donde se puede construir a más de 64 bloques de la muralla y proteger una base con un Centinela a más de 128 (si su dueño pasa 30 días sin entrar, la base deja de estar protegida y él recupera el Centinela y las torretas), el Mercado de Candela en la plaza (muebles, materiales y comida; /mercado, /armeria y /inmobiliaria no llevan hasta la tienda: muestran una flecha y la distancia hasta la tienda, y allí hay que hablar con quien atiende; solo la abren si ya se está junto al puesto; /mercado: comprar, vender y comerciar con otros jugadores), la Armería de Casilda Mandoble en el centro (/armeria: armas, armaduras, kits de combate, pociones y la defensa de las bases; las armas que se compran ahí son personales: llevan el nombre de su dueño y nadie más puede cogerlas, ni del suelo ni de un cofre ni de su tumba; si se pierden, se recuperan en la pestaña «Mis armas» por la cuarta parte de su precio, con sus encantamientos y su desgaste, y la perdida desaparece; si aún están en una tumba protegida, hay que recogerlas allí; en la misma pestaña se registran, también por la cuarta parte, las fabricadas o encontradas, menos las de madera y piedra), el Taller de Roque Yunque en el centro (/taller lleva una flecha hasta él: repara el equipo, sube o añade encantamientos, graba nombres en color, desguaza lo viejo para recuperar materiales y vende tres piezas encantadas que cambian cada día), Fausto Petardo, en la misma Armería (/arsenal: armas especiales; dieciocho escudos, de 550 a 1200 monedas, que son objetos de verdad; y aspectos para armas: los de arcos, ballestas, mazas y tridente, a 500 monedas; los de espadas, picos y lanzas, doce diseños en cada material, a 500 en madera y piedra, 1250 en cobre y hierro, 3000 en oro, 4000 en diamante y 6000 en netherita; y los exclusivos, que solo existen en un material, de 1000 a 12 000; un aspecto no es un arma, sino otro dibujo para las que ya se tienen; en su tienda se elige el arma y después el aspecto: cada una lleva uno solo, cambiarlo es gratis y quien recoge un arma ajena no se queda con su aspecto; las armas especiales, los escudos de Fausto, los instrumentos y los objetos del Bazar no se pierden al morir; las armas especiales y los escudos de Fausto se gastan, pero no se rompen: Roque les hace el mantenimiento), el Bazar de Gus Bemol en el centro (/bazar: juguetes y objetos raros, de 100 a 20000 monedas; el pollo de goma chilla al golpear con él y mientras se aprieta con el clic derecho, cambia de tono al mirar arriba o abajo y se lanza agachándose; no hace daño), Pizza Calva, de Vito, en el centro (/comida: pizzas, carne, pan y dulces), el Casino en el Barrio de las Artes, al sur (/casino lleva una flecha hasta él: una rueda con una tirada gratis al día, tragaperras, la Megaloot, La Veta, La Caída, El Cohete, La Torre, La Garra, mesas de Veintiuna y ruleta, carreras de cerdos y, en el ala este, la barra de Manoli: copas de 10 a 30 monedas, que marean si se beben varias seguidas, tapas de 5 a 10, que bajan el mareo, y agua gratis, que lo quita; solo con monedas del juego), la tienda de instrumentos de Lola Corchea en Musicalvos, en el centro (/instrumentos: guitarras, violín, saxofón, tambor y otros; se prueban 15 segundos dentro de la tienda y cuestan de 100 a 6000 monedas), la Sastrería de la abuela Pura en el centro (/sastreria: mochilas, alas y otros complementos para la espalda; la mochila también es personal y, si se pierde, se recupera allí, vacía, por la cuarta parte de su precio), la inmobiliaria de Amparo en la plaza (/inmobiliaria: los jugadores se compran y venden parcelas medianas y grandes, que se entregan vacías; quien vende recibe el 90 %), Discord (/discord vincula la cuenta de Discord con la del juego y mete al jugador en nuestro servidor de Discord: da el rol Minecrafter, 600 monedas una sola vez y avisos por mensaje privado, por ejemplo si atacan tu base), CalvosCraft Launcher (opcional, se descarga en minecraft.calvos.gg; añade chat de voz, mapa, gestos e inicio de sesión automático) y los vecinos de la ciudad, a los que se les habla con \
		un clic. Las monedas se ganan con el regalo diario, el encargo del día, las misiones semanales (cinco, que cambian cada lunes: tres que propone un vecino, una para jugar en grupo y otra de todo el servidor; la de grupo vale desde dos personas y los recados cuentan como misiones de vecinos; con cuatro se completa la semana y se consiguen además dos tiradas gratis en la Calvomática y tres en las tragaperras; se ven en /perfil semana y se cobran solas), las misiones de los vecinos y sus recados, los Juegos del Calvo, los eventos, construir en una parcela (100 monedas al día por unos 15 minutos y al menos 100 bloques, en la propia o en la de quien le haya dado permiso), el globo de carga, los cabecillas y sus mapas del tesoro, los jefes de mazmorra, los progresos, los lugares de la ciudad y del mundo salvaje y vendiendo a Candela o a otros jugadores; se gastan en parcelas, las tiendas, la Calvomática, el Casino y el Party Club Sahur. Solo si preguntan dónde está alojado el servidor, di que en Nubimio.com. \
		Los comandos de los jugadores son solo estos; escríbelos siempre entre comillas, como "/casa lista"; no menciones ninguno más: /ayuda (menú con lo más importante), /ivy (preguntarte), /novedades (qué ha cambiado en cada actualización; con el modpack, también con la tecla F1), /pasaporte (doce planes para conocer la ciudad, en cualquier orden; se elige uno y una flecha lleva hasta allí; cada sello da 25 monedas y los doce, el título «De la casa»; es lo mejor para quien acaba de llegar), /discord, /parcela, /parcela permisos, /amigos, /amigos llamar Nombre, /creativo, /baul, /baul guardar, /baul ampliar, /mochila (abrir la que se lleva puesta), /base (ver las bases del mundo salvaje y sus torretas), /ciudad (volver a la plaza), /salvaje, \
		/tumba (tras morir, ver qué guarda la tumba y dónde está; los objetos esperan en ella sin fecha límite; durante 8 minutos solo puede abrirla su dueño y, si le derrotó otro jugador, también ese jugador; después, cualquiera; se llega siguiendo la brújula o viajando por 100 monedas desde ese mismo menú), /noria, /fiesta, /casa guardar y /casa (guardar un lugar y volver; hasta tres, si se añade un nombre; es lo que en otros servidores se llama sethome y home), /casa lista, /casa borrar nombre, /perfil (el menú que lo reúne todo, también con la tecla C o, en Bedrock, agachándose y abriendo el inventario, en seis pestañas: Hoy, con lo pendiente; Mi casa, con sus parcelas y su baúl; Ciudad, con los juegos, las tiendas y, en «Fuera de la ciudad», los rumores, los tesoros, el globo de carga y la noche de caza; Amigos, donde también se envían monedas y correos; Ajustes, con las notificaciones, la skin, la contraseña y las recetas; y Progreso, con el pasaporte y los lugares del mundo, donde está «Mi colección», con todo lo ganado y comprado: títulos, gorros, auras, entradas de parcela y premios de las estatuas, que se ponen y se quitan con un clic (hay 18 auras: cinco salen en la Calvomática, una es del último rango y doce se compran ahí con monedas, de 1000 a 12 000; con el modpack, el título y el aura se cambian también en el inventario; un gorro es de quien se lo pone: si lo pierde, ahí lo recupera gratis); arriba se ve el rango de vecino), /rango (el rango de vecino: ocho, de «De paso» a «Patrimonio local»; sube con las misiones de los vecinos, los lugares de la ciudad y del mundo, las semanas completas, los recados, lo que se aporta a las estatuas y los trofeos; cada uno da un título para llevar sobre la cabeza, algunos dan tiradas gratis en la Calvomática y el último, el aura «Estrellas»; no da ventaja en combate, no se compra y nunca baja), /monedas, /monedas ganar (todas las formas de conseguirlas), /pagar (elegir a quién y cuánto) o /pagar Nombre cantidad, /paquetes (en la ciudad: enviar objetos a otro jugador, aunque no esté en línea, y recoger los recibidos; hasta 6 objetos en el buzón de cada jugador, 24 en total por buzón; en «Mis envíos» se ve si se han recogido y se pueden recuperar), /mercado, /mercado encargos (pedir materiales a otros jugadores o entregar lo que piden), /armeria, /arsenal, /taller, /comida, /bazar, /instrumentos, /sastreria, /inmobiliaria, /misiones (la libreta: las historias de los vecinos, con pruebas de acción como atrapar a un ladrón, espantar cabras, torear, recoger lo que cae en los círculos dorados o volar entre aros, que si se fallan se repiten en el mismo sitio; y, en la última casilla, la historia semanal «¿Quién ha sido?», con un capítulo nuevo cada lunes, cada uno de un vecino distinto; la puede empezar cualquiera desde el primer día, se hace en orden y quien falta una semana no pierde nada; 100 monedas por capítulo y, al completar los catorce, el título «Buena persona» y tres tiradas gratis en la Calvomática; no reveles quién hace los favores), /misiones recados (los dos de hoy, para quien ha completado la historia de algún vecino: uno de entrega, de 40 monedas, y otro con varios pasos, de 60), /carnaval (solo del 5 al 14 de febrero de 2027: la plaza decorada, la historia «¿Quién se ha llevado la sardina?», que empieza con Vito en Pizza Calva y tiene seis partes de 50 monedas, y el Entierro de la Sardina en la plaza, también para todos el martes 9 a las 21:00, hora peninsular; al completarla se recibe la Máscara de Carnaval 2027, que no volverá a salir y se recupera con /carnaval recuperar; esos días, en La patata caliente, todos llevan la misma máscara; no reveles quién se llevó la sardina), /calvomatica (enseña con una flecha el camino hasta la máquina de la plaza; las tiradas se hacen junto a ella), /casino (en las tragaperras, La Veta, La Caída y la rueda salen también tiradas gratis de la Calvomática, y en la Calvomática, tiradas gratis de las tragaperras), /clasificacion (combates entre jugadores), /juegos (partidas cortas, con el inventario guardado; los viernes a las 21:00 hay torneo, tres juegos seguidos: hacen falta tres personas y se espera hasta 15 minutos a que las haya; y los sábados a las 22:00, el asalto del Rey Creeper, que además de monedas da diamantes, experiencia y, si se le vence, manzanas doradas, un objeto al azar y a veces una pieza exclusiva, como muy tarde a la tercera victoria sin conseguir ninguna: la maza El Petardazo, el Manto real, el Trono del rey, para sentarse en la parcela, o Mechita, una creeper pequeña para el hombro; la dinamita del rey se le devuelve con un golpe y en su última fase hay una tormenta: hay que llevarlo a un círculo azul; salvo la guardia y las partidas por el récord, nadie empieza las partidas: cada 30 minutos el servidor propone tres juegos, se vota y se sortea uno entre los votos, y quien vota participa; hacen falta dos personas; Brocha gorda sale en la votación con cuatro jugadores conectados, y Los esbirros, la pelea contra los tres jefes de la guardia del Rey Creeper, con tres (la primera victoria de cada día da 300 monedas); a El menú del día y a Simón dice se puede jugar sin compañía por el récord en cualquier momento, sin ganar monedas), /juegos guardia (la guardia de la fortaleza: de una a cuatro personas, cuando quieran; cinco oleadas de criaturas sin el Rey Creeper y otras más difíciles por el récord; cada vez con una regla distinta; hasta 40 monedas a solas y 80 cada uno en grupo; no se puede empezar si falta poco para una votación o un evento), /contrarreloj (carreras contra el reloj, a cualquier hora y también a solas: a pie por los tejados de la ciudad o en barca por el río; se pasa por todos los aros, en orden, y algunos lanzan por el aire hasta el tejado siguiente; quien se cae vuelve al último aro; cada recorrido tiene medalla de bronce, de plata y de oro, que dan 50, 100 y 200 monedas una sola vez, y la primera carrera de cada día da 30; /contrarreloj marcas enseña los mejores tiempos y /contrarreloj salir abandona), /globo (flecha hasta el globo de carga, cuando hay uno en el mundo salvaje; el primero de cada día da 300 monedas a quien ayude a vencer a los guardias), /descubrir (misión para conocer los lugares de la ciudad: una flecha guía hasta cada uno; dan monedas la primera vez y, al encontrarlos todos, una tirada gratis), /descubrir mundo (treinta y un tipos de construcciones fuera de la ciudad: aldeas, templos, minas…; de 40 a 200 monedas la primera de cada tipo y 25 las siguientes, y una tirada gratis cada diez tipos; las mazmorras también cuentan, al llegar a su última planta, donde un jefe da 450 monedas a cada persona que ayude a vencerlo; lejos de la ciudad aparecen además cabecillas, criaturas con nombre propio que dan de 20 a 40 monedas), /rumor (uno al día: una pista y una flecha hasta un lugar de fuera de la ciudad que al jugador le falta por descubrir; no paga nada por sí mismo, el lugar da sus monedas; /rumor seguir vuelve a poner la flecha y /rumor dejar lo abandona), /tesoro (flecha hasta el cofre del mapa del tesoro que llevan algunos cabecillas: 300 monedas con tres guardianes, 375 con cuatro o 450 con cinco, y objetos), /caza (noche de caza: los miércoles a las 21:00, durante 45 minutos, tres criaturas gigantes fuera de la ciudad; una flecha lleva hasta la más cercana y quien ayuda a vencerlas gana monedas y un trofeo para su parcela), /concurso (concurso de construcción: el lunes sale un tema, se construye y se presenta la parcela durante la semana, y el domingo de 20:00 a 21:30 se visitan las obras y se vota; quien gana recibe monedas y el cartel de Obra de la semana; quien no presenta obra y pone al menos 100 bloques en la de un amigo gana 100 monedas; no se puede votar la obra propia ni una en la que se haya construido esa semana, pero sí las de los amigos), /sebusca (carteles de recompensa: ofrecer monedas a quien derrote a un jugador), /ir (ir con alguien, con botones), \
		/traer Nombre (proponerle que venga), /aceptar, /rechazar (con el modpack, las peticiones salen en una tarjeta que se acepta con F6 y se rechaza con F8; en Bedrock, la tarjeta se contesta agachándose y abriendo el inventario), /mensaje Nombre texto (en privado), /responder texto, /correo enviar Nombre texto (si no está conectado), /ignorar Nombre, /skin (con el nombre de una cuenta oficial), /skin quitar, /sentarse, /recetas, \
		/muebles (en modo creativo, en la parcela: todos los muebles, gratis), pestaña CalvosCraft del inventario en modo creativo (copias de adorno de armas, escudos, aspectos, instrumentos, juguetes, gorros y mochilas de la ciudad, y las fotos propias del fotomatón; en Bedrock o sin modpack están en /muebles; se colocan con clic derecho en la propia parcela y se retiran con clic izquierdo; no se usan ni se venden, y al salir del modo creativo desaparecen del inventario, pero las colocadas se quedan), /exponer (colocar en la propia parcela armas con dueño, escudos, instrumentos, juguetes, gorros y mochilas vacías, sobre una peana, en una vitrina, en la pared o en el suelo; es gratis, nadie más puede cogerlos y se recogen con un clic; las tiendas dicen en qué parcela está cada uno), /parcela ambiente (la hora del día y lo que cae del cielo en las parcelas propias, de 800 a 1600 monedas; se prueba gratis), /parcela fotos (en modo creativo, en la parcela: copias de las últimas seis fotos del fotomatón, para colgarlas en marcos), /parcela libres, /parcela visitar Nombre, /parcela pasear (en la ciudad: visitar una detrás de otra las parcelas que más gustan, las que tienen obra reciente o las de los amigos; en la placa de cada una se da «Me gusta», y el dueño lo lee en sus avisos), /mano (solo en Bedrock: pasa a la otra mano lo que se sujeta, como una antorcha, que ilumina al caminar; en Java es la tecla F), /java (solo en Bedrock: qué se desbloquea con la versión de Java, como el chat de voz, el mapa grande y los shaders), /gestos (saludar, bailar o señalar), /musica (grabar una canción del servidor o una propia en un disco, un cuerno de cabra o una cabeza y oírla en un tocadiscos), /voicechat invite Nombre, /contraseña (cambiarla) y /vincular (unir la cuenta de Java y la de Bedrock para jugar en las dos con la misma partida: en Java da un código que se escribe en Bedrock). Si no sabes algo, dilo y remite a /ayuda o a /discord.""";

	/** Lo último del chat público. Con esto se sigue una conversación. */
	private record Linea(String quien, String texto, long cuando) {
	}

	private static final ArrayDeque<Linea> CHARLA = new ArrayDeque<>();
	private static final int RECUERDA = 14;
	private static final long OLVIDA_MS = 10 * 60_000L;
	/** Lo que se espera a que alguien le conteste sin nombrarla, y lo que se deja en paz a la Ivy de Discord si no responde. */
	private static final long SIGUE_MS = 45_000L, REPOSO_MS = 60_000L;
	private static final Pattern ORDEN = Pattern.compile("[\"«“](/[^\"»”]+)[\"»”]"), NOMBRA = Pattern.compile("(?<![\\p{L}\\p{N}/.])/(\\p{L}+)");
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM, HH:mm", Locale.of("es", "ES"));
	private static long hablo, reposo;
	private static boolean escuchando;

	private static final Map<UUID, Long> ULTIMA = new ConcurrentHashMap<>();
	private static final AtomicInteger GIRO = new AtomicInteger();
	private static SaberIvy saber;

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
		saber(); // Un error en el archivo se ve al arrancar, y no con la primera pregunta.
		ejecutor = Executors.newFixedThreadPool(2, Thread.ofPlatform().daemon().name("calvoscraft-ivy-", 1).factory());
		ServerMessageEvents.CHAT_MESSAGE.register((mensaje, autor, tipo) -> {
			if (!Sesion.iniciada(autor)) {
				return;
			}
			String texto = mensaje.signedContent();
			if (texto == null || SitioCompartido.es(texto)) {
				return;
			}
			if (MENCION.matcher(texto).find() && puedeHablar(autor.getUUID())) {
				contestar(autor, limpiarEntrada(texto), true);
			} else if (sigue()) {
				contestar(autor, limpiarEntrada(texto), false);
			}
			anotar(autor.getGameProfile().name(), limpiarEntrada(texto));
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
		Component pregunta = Chat.jugador(autor, Component.literal(limpio));
		for (ServerPlayer p : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			if (Sesion.iniciada(p) && !Nombres.ignora(p, autor)) {
				p.sendSystemMessage(pregunta);
			}
		}
		contestar(autor, limpio, true);
		anotar(autor.getGameProfile().name(), limpio);
	}

	private static void anotar(String quien, String texto) {
		if (!texto.isEmpty()) {
			CHARLA.addLast(new Linea(quien, texto, System.currentTimeMillis()));
			if (CHARLA.size() > RECUERDA) {
				CHARLA.removeFirst();
			}
		}
	}

	/** Si acaba de hablar, puede que le estén contestando. Lo decide ella, de uno en uno. */
	private static boolean sigue() {
		return !escuchando && piensa() && System.currentTimeMillis() - hablo < SIGUE_MS;
	}

	private static boolean piensa() {
		return apiUrl == null && Central.conectada() && System.currentTimeMillis() >= reposo;
	}

	/** @param directa si la ha nombrado: entonces siempre contesta */
	private static void contestar(ServerPlayer autor, String texto, boolean directa) {
		if (texto.isEmpty()) {
			return;
		}
		String nombre = autor.getGameProfile().name();
		boolean bedrock = Bedrock.es(autor);
		if (!piensa()) {
			encolar(nombre, texto, bedrock);
			return;
		}
		if (directa) {
			autor.sendSystemMessage(Texto.de("&dIvy está escribiendo…"), true);
		} else {
			escuchando = true;
		}
		Central.llamar("charla", peticion(autor, texto, directa), (que, r) -> {
			if (!directa) {
				escuchando = false;
			}
			String dice = que == 200 && r.has("texto") && !r.get("texto").isJsonNull() ? limpiarSalida(r.get("texto").getAsString()) : null;
			if (que != 200 && que != 429) {
				reposo = System.currentTimeMillis() + REPOSO_MS;
			}
			if (dice != null && !dice.isEmpty() && existen(dice)) {
				publicar(CalvosCraft.servidor(), dice);
			} else if (directa) {
				publicar(CalvosCraft.servidor(), respuestaLocal(nombre, texto, bedrock));
			}
		});
	}

	/** Una orden que no existe es peor que una respuesta corta. */
	private static boolean existen(String dice) {
		return NOMBRA.matcher(dice).results().allMatch(m -> Ordenes.visible(m.group(1)));
	}

	private static JsonObject peticion(ServerPlayer j, String texto, boolean directa) {
		long ahora = System.currentTimeMillis();
		JsonObject o = new JsonObject();
		o.addProperty("quien", j.getGameProfile().name());
		o.addProperty("uuid", j.getUUID().toString());
		o.addProperty("texto", texto);
		o.addProperty("directa", directa);
		CHARLA.removeIf(l -> ahora - l.cuando > OLVIDA_MS);
		JsonArray charla = new JsonArray();
		for (Linea l : CHARLA) {
			JsonObject x = new JsonObject();
			x.addProperty("quien", l.quien);
			x.addProperty("texto", l.texto);
			x.addProperty("hace", (ahora - l.cuando) / 1000);
			charla.add(x);
		}
		o.add("charla", charla);
		o.add("partida", lista(partida(j)));
		boolean bedrock = saber().enBedrock(texto, Bedrock.es(j));
		o.add("saber", lista(saber().buscar(texto, 4).stream().filter(h -> !h.tema().cortesia())
			.map(h -> "Sobre " + h.tema().nombre() + ": " + String.join(" ", bedrock ? h.tema().bedrock() : h.tema().java())).toList()));
		o.addProperty("guia", PROMPT_SISTEMA);
		return o;
	}

	private static JsonArray lista(List<String> l) {
		JsonArray a = new JsonArray();
		l.forEach(a::add);
		return a;
	}

	/** Lo que Ivy vería si estuviera atenta: nunca dónde está nadie fuera de la ciudad ni nada de su base. */
	private static List<String> partida(ServerPlayer j) {
		UUID id = j.getUUID();
		String nombre = j.getGameProfile().name();
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		List<String> l = new ArrayList<>();
		l.add("Es " + FECHA.format(LocalDateTime.now(Economia.ZONA)) + " en España; en el juego es de " + (CalvosCraft.servidor().overworld().isDarkOutside() ? "noche." : "día."));
		List<String> estan = CalvosCraft.servidor().getPlayerList().getPlayers().stream().filter(p -> Sesion.iniciada(p) && !Visible.oculto(p)).limit(30).map(p -> p.getGameProfile().name()).toList();
		l.add("Conectados: " + String.join(", ", estan) + ".");
		l.add(nombre + " juega en " + (Bedrock.es(j) ? "Bedrock" : "Java") + " y está " + donde(j) + ".");
		if (j.isAlive() && !j.getAbilities().instabuild && (j.getHealth() <= 8 || j.getFoodData().getFoodLevel() <= 6)) {
			l.add(nombre + " está en apuros: " + (int) Math.ceil(j.getHealth()) + " de vida sobre " + (int) j.getMaxHealth() + " y " + j.getFoodData().getFoodLevel() + " de comida sobre 20.");
		}
		l.add(Economia.pendiente(id) ? "No ha recogido el regalo de hoy, que se le da en persona." : "Ya ha recogido el regalo de hoy; lleva " + c.racha + (c.racha == 1 ? " día seguido." : " días seguidos."));
		Encargos.Encargo e = Encargos.hoy();
		l.add("Encargo del día: " + e.que() + ". " + (Encargos.cobrado(id) ? "Ya lo ha cobrado." : "Lleva " + Encargos.llevo(j) + " de " + e.cuanto() + "."));
		int parcelas = Parcelas.de(id).size();
		String rango = Rango.nombre(id);
		l.add("Tiene " + c.monedas + " monedas, " + (parcelas == 0 ? "ninguna parcela" : parcelas == 1 ? "una parcela" : parcelas + " parcelas") + (rango == null ? "." : " y el rango «" + rango + "»."));
		String evento = Consejos.siguiente();
		if (evento != null) {
			l.add("Próximo evento: " + evento);
		}
		return l;
	}

	private static String donde(ServerPlayer j) {
		if (Juegos.juega(j)) {
			return "en mitad de una partida de los Juegos del Calvo";
		}
		if (j.level().dimension() == Level.NETHER) {
			return "en el Nether";
		}
		if (j.level().dimension() == Level.END) {
			return "en el End";
		}
		return !Proteccion.ciudad(j) ? "fuera de la ciudad, en el mundo salvaje" : Obra.activa(j) ? "construyendo en modo creativo en una parcela" : "en la ciudad";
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

	private static void encolar(String nombre, String texto, boolean bedrock) {
		if (ejecutor == null || texto.isEmpty()) {
			return;
		}
		ejecutor.execute(() -> {
			long inicio = System.currentTimeMillis();
			String respuesta = apiUrl != null ? pedirApi(nombre, texto, bedrock) : null;
			if (respuesta == null || respuesta.isBlank()) {
				respuesta = respuestaLocal(nombre, texto, bedrock);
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
		Component linea = Chat.vecino("ivy", vestir(respuesta));
		for (ServerPlayer p : servidor.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(p)) {
				p.sendSystemMessage(linea);
			}
		}
		anotar("Ivy", respuesta);
		hablo = System.currentTimeMillis();
		Discord.comoIvy(respuesta);
	}

	/** Las órdenes, en amarillo: con un clic quedan escritas en el chat, a falta de pulsar Intro. */
	private static Component vestir(String respuesta) {
		MutableComponent c = Component.empty().withStyle(ChatFormatting.WHITE);
		Matcher m = ORDEN.matcher(respuesta);
		int desde = 0;
		while (m.find()) {
			String orden = m.group(1);
			c.append(Component.literal(respuesta.substring(desde, m.start())))
				.append(Component.literal("\"" + orden + "\"").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.SuggestCommand(orden.replaceFirst(" (Nombre|nombre)\\b.*", " ")))
					.withHoverEvent(new HoverEvent.ShowText(Texto.de("&7Haz clic para escribirlo en el chat")))));
			desde = m.end();
		}
		return c.append(Component.literal(respuesta.substring(desde)));
	}

	private static String pedirApi(String nombre, String texto, boolean bedrock) {
		try {
			JsonObject cuerpo = new JsonObject();
			cuerpo.addProperty("model", modelo);
			JsonArray mensajes = new JsonArray();
			JsonObject sis = new JsonObject();
			sis.addProperty("role", "system");
			sis.addProperty("content", CARACTER + PROMPT_SISTEMA + "\n\nPuede servirte lo siguiente, que es exacto:\n" + datos(texto, bedrock));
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
		return limpio.length() > 330 ? limpio.substring(0, 330) + "…" : limpio;
	}

	// --- Lo que sabe sin consultar a nadie -------------------------------------------------------------

	private static SaberIvy saber() {
		if (saber == null) {
			Map<String, String> valores = Map.of(
				"encargo", String.valueOf(Encargos.PAGA), "tirada", String.valueOf(Calvomatica.PRECIO), "dias", String.valueOf(Antiguedad.DIAS), "horas", String.valueOf(Antiguedad.HORAS),
				"mediana", miles(Plano.Tamano.MEDIANA.precio), "grande", miles(Plano.Tamano.GRANDE.precio)
			);
			try (Reader r = new InputStreamReader(IvyChat.class.getResourceAsStream("/calvoscraft/saber_ivy.json"), StandardCharsets.UTF_8)) {
				saber = new SaberIvy(r, valores, Ordenes::visible);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return saber;
	}

	/** Con cuatro cifras, juntas; con más, separadas: «3000» y «15 000». */
	private static String miles(int n) {
		return Texto.numero(n);
	}

	private static String elegir(List<String> frases) {
		return frases.get(Math.floorMod(GIRO.getAndIncrement(), frases.size()));
	}

	/** Lo que mejor responde a la pregunta, para que el modelo externo no se invente nada. */
	private static String datos(String texto, boolean bedrock) {
		boolean b = saber().enBedrock(texto, bedrock);
		StringBuilder s = new StringBuilder(b ? "Quien pregunta juega en Bedrock." : "Quien pregunta juega en Java.");
		for (SaberIvy.Hallazgo h : saber().buscar(texto, 4)) {
			s.append("\nSobre ").append(h.tema().nombre()).append(": ").append(String.join(" ", b ? h.tema().bedrock() : h.tema().java()));
		}
		return s.toString();
	}

	private static String respuestaLocal(String nombre, String texto, boolean bedrock) {
		List<SaberIvy.Hallazgo> l = saber().buscar(texto, 2);
		if (l.isEmpty()) {
			return elegir(List.of(
				"Ahí me has pillado, " + nombre + ". Si es del juego, dímelo con otras palabras; si es de la vida, pregúntale a Maruja, que tiene respuesta para todo.",
				"Ni idea, " + nombre + ", y mira que me gusta tener razón. Del servidor, en cambio, puedes preguntarme por parcelas, viajes, monedas o controles.",
				"Lo he consultado con Nube y opina que es hora de comer. Pregúntame por el servidor y te responderé yo.",
				"Esa me la guardo para pensarla en la cúpula. Si era una duda del juego, prueba con \"/ayuda\"."
			));
		}
		SaberIvy.Tema t = l.getFirst().tema();
		if (!l.getFirst().seguro()) {
			String otro = l.size() > 1 && !l.get(1).tema().cortesia() ? " o " + l.get(1).tema().nombre() : "";
			return "No sé si te he entendido, " + nombre + ". ¿Quieres saber esto: " + t.nombre() + otro + "? Pregúntamelo con esas palabras.";
		}
		return elegir(saber().enBedrock(texto, bedrock) ? t.bedrock() : t.java()).replace("{nombre}", nombre);
	}

	public static void cerrar() {
		if (ejecutor != null) {
			ejecutor.shutdownNow();
			ejecutor = null;
		}
	}
}
