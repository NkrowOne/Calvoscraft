package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import com.mojang.authlib.GameProfile;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import gg.calvos.craft.ciudad.Obras;
import gg.calvos.craft.ciudad.Plano;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Quién tiene qué: parcelas, monedas y cosméticos. Vive en world/calvoscraft/datos.json, junto al mundo, para que entren en la misma copia. */
public final class Parcelas {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static final class Titulo {
		public UUID dueno;
		/** Quién más construye en ella. En el archivo conserva el nombre de cuando los amigos y los permisos eran la misma lista. */
		@SerializedName("amigos")
		Set<UUID> permisos = new HashSet<>();
		/** Falso en las de antes del modo creativo hasta que su dueño recupera lo que guardaba en ellas (ver Mudanza). */
		public boolean creativa;
		/** Por cuánto se vende en la inmobiliaria, o 0 (ver Inmobiliaria). */
		int venta;
		/** Recién comprada a otro jugador: hasta que termina de vaciarse, nadie construye en ella. */
		boolean porVaciar;
		/** A quién le gusta y si tiene algo construido (ver Paseo). */
		Paseo.Ficha ficha = new Paseo.Ficha();
	}

	/** Un punto de la ciudad. */
	public record Sitio(int x, int y, int z) {
	}

	/** Lo que cada jugador lleva ganado. Se cambia con {@link #cambiar}, que lo guarda. */
	public static final class Cuenta {
		public int monedas;
		/** Tiradas gratis de la Calvomática. */
		public int fichas;
		/** Último día en que se recogió el regalo, y cuántos seguidos van. */
		public long dia;
		public int racha;
		public int mejorRacha;
		/** El día de su primer regalo. */
		public long primero;
		/** Tiradas desde el último premio dorado. */
		public int sinOro;
		public Set<String> auras = new TreeSet<>();
		public String aura;
		/** Los que dan los adornos repetidos de la Calvomática: con ellos se elige uno que falte (ver Premios.Rareza). */
		public int vales;
		/** Las armas exclusivas que ha ganado, cuántas veces se le ha entregado cada una, sus victorias para las que se ganan luchando y sus reparaciones gratis (ver Armas y Taller). */
		public Set<String> armas = new TreeSet<>();
		/** Los aspectos que ha comprado para armas corrientes (ver Aspectos). */
		public Set<String> aspectos = new TreeSet<>();
		/** El que ha elegido para cada arma; vacío si no quiere ninguno (ver Aspectos.Hueco). */
		public Map<String, String> aspectoPuesto = new TreeMap<>();
		public Map<String, Integer> ejemplares = new TreeMap<>();
		public Map<String, Integer> victorias = new TreeMap<>();
		/** Lo gastada que está cada arma exclusiva: la que se vuelve a entregar sale igual. */
		public Map<String, Integer> desgaste = new TreeMap<>();
		public int arreglos;
		/** Las armas y las mochilas a su nombre, por su número, y cuántas van (ver Personales). */
		Map<Integer, Personales.Pieza> personales = new TreeMap<>();
		int personal;
		/** Los gorros de la Calvomática que se ha puesto: ya son solo suyos (ver Coleccion). */
		Set<String> gorros = new TreeSet<>();
		/** Los instrumentos y objetos de feria que ha conseguido (ver Feria). */
		public Set<String> feria = new TreeSet<>();
		/** El complemento que lleva a la espalda, o null. */
		public String espalda;
		/** El día en que compró por última vez una pieza de la vitrina (ver Taller). */
		public long vitrina;
		/** Los recados de los vecinos que ha entregado en {@link #diaRecados} (ver Recados). */
		public long diaRecados;
		public List<String> recados = new ArrayList<>();
		/** Los que le tocan en {@link #diaRecadosDeHoy}, y qué día se le ofreció cada uno de los que tienen pasos. */
		long diaRecadosDeHoy;
		List<String> recadosDeHoy = new ArrayList<>();
		Map<String, Long> recadosDados = new TreeMap<>();
		/** Los ambientes que ha comprado y el que tienen sus parcelas, o null (ver Ambientes). */
		public Set<String> ambientes = new TreeSet<>();
		public String ambiente;
		/** Tiradas sin un ultrarraro en cada cápsula que no es la clásica. */
		public Map<String, Integer> sinOroDe = new TreeMap<>();
		/** De qué cápsula es la tirada sin entregar y lo que costó, para devolverlo. */
		public String tiradaDe;
		public int tiradaPrecio;
		/** Monedas regaladas a otros en {@link #diaEnvio}. */
		public int enviadas;
		public long diaEnvio;
		/** Último recordatorio del modpack: de qué versión y qué día. */
		public String modpack;
		public long diaModpack;
		/** Si ya ha visto la ventana que ofrece el launcher o el modpack a quien juega sin mods. */
		public boolean sinModpack;
		/** De qué funciones se le ha contado ya que necesitan nuestros mods (ver Necesita). */
		public Set<String> necesita = new TreeSet<>();
		/** Día en que se le contó a quien viene de Bedrock que en Java se ve completo (ver Vistas). */
		public long diaVistas;
		/** El encargo de Ivy: de qué día es, por dónde iba la cuenta al empezar y en qué punto está. */
		public long encargo;
		public int encargoBase;
		public boolean encargoAvisado;
		public boolean encargoCobrado;
		/** Las misiones semanales: de qué lunes son, por dónde iba cada cuenta al empezar, un bit por misión cobrada, lo aportado a la del servidor y las semanas completas (ver Semana). */
		public long semana;
		public int[] semanaBase = new int[Semana.TAREAS];
		public int semanaHechas;
		public int semanaAporte;
		public int semanas;
		/** El último concurso de construcción del que conoce el tema (ver Concurso). */
		long concurso;
		/** Del Party Club Sahur: el pase de la sala VIP, su mejor marca en cada nivel de las máquinas de baile y las fotos que ha pedido en {@link #diaFotos} (ver Fiesta, Baile y Fotomaton). */
		public boolean vip;
		public Map<String, Integer> baile = new TreeMap<>();
		public int fotos;
		public long diaFotos;
		/** De las contrarreloj: su mejor tiempo en cada recorrido, en milésimas de segundo, las medallas que ha cobrado en cada uno y el último día que terminó una (ver Contrarreloj). */
		Map<String, Integer> crono = new TreeMap<>();
		Map<String, Integer> cronoMedallas = new TreeMap<>();
		long diaCrono;
		/** Las últimas fotos en las que ha salido (ver Fotomaton). */
		List<Fotomaton.Foto> susFotos = new ArrayList<>();
		/** Lo que ha hecho desde siempre y Minecraft no cuenta: partidas, ventas, misiones… */
		public Map<String, Integer> hechos = new TreeMap<>();
		/** Monedas que Candela le ha pagado en {@link #diaVenta}. */
		public int vendido;
		public long diaVenta;
		/** Los pedidos de Candela que ha entregado ese día. */
		public List<String> entregados = new ArrayList<>();
		/** Segundos de vuelo comprados cuando el vuelo se vendía. Se devuelven en monedas al arrancar. */
		public int vuelo;
		/** Lo cobrado en el mercado mientras no estaba, para contárselo al volver. */
		public int ventas;
		/** Las misiones de los vecinos: capítulos completados de cada uno, la que está en marcha y por qué paso va (ver Misiones). */
		public Map<String, Integer> capitulos = new TreeMap<>();
		public String mision;
		/** El último capítulo de la historia semanal del que ya sabe (ver Serie). */
		int serieAvisado;
		/** La última fiesta que se le ha anunciado: «carnaval2027» (ver Fiestas). */
		String fiestaAvisada;
		public int paso;
		public int base;
		public int avance;
		/** Las completadas en {@link #diaMisiones}. */
		public int misionesHoy;
		public long diaMisiones;
		/** Los sellos del pasaporte y el día de cada uno, o 0 si ya lo había hecho antes de que existiera; y si se ha mirado eso (ver Recorrido). */
		Map<String, Long> sellos = new TreeMap<>();
		boolean recorrido;
		/** Las invitaciones rechazadas en {@link #diaRechazo}, y los días en los que se ha llegado al límite. */
		int rechazos;
		long diaRechazo;
		int diasCallado;
		/** El día en que abrió su pasaporte por última vez, o 0 si desde entonces ha conseguido otro sello: hasta que lo abre, «Mi perfil» lo destaca. */
		long pasaporteVisto;
		/** Si ha llegado algo a su baúl y aún no lo ha abierto. */
		boolean baulNuevo;
		/** El encargo de Lola: un bit por vecino que ya la ha oído, los préstamos en {@link #diaPrestamo} y hasta cuándo vale su descuento, que se da una sola vez (ver Trompeta). */
		int trompeta;
		/** Ha aceptado ese encargo y no lo ha terminado ni lo ha dejado: Lola no le vende nada. */
		boolean conLola;
		int prestamos;
		long diaPrestamo;
		long rebajaHasta;
		boolean rebajaDada;
		/** Cuándo se ve el avance en pantalla, y si aún no conoce a Ivy (ver Seguimiento). */
		public int avanceVisto;
		public int guia;
		/** Los lugares de la ciudad que ha descubierto y los que ya sabe que existen (ver Descubre). */
		public Set<String> lugares = new TreeSet<>();
		public Set<String> lugaresAvisados = new TreeSet<>();
		/** Las clases de construcciones del mundo libre que conoce, y en cuáles ha estado (ver Explora). */
		public Set<String> mundo = new TreeSet<>();
		public Set<String> sitios = new TreeSet<>();
		/** Cuántas tiradas gratis ha recibido por las clases que conoce. */
		public int mundoPremios;
		/** Lo cobrado en {@link #diaLibre} por lo que se repite fuera de la ciudad: construcciones y cabecillas. */
		public int libre;
		public long diaLibre;
		/** El día de su último mapa del tesoro, adónde lleva el que tiene, o null, hasta cuándo y cuántos lo guardan (ver Tesoros). */
		public long diaTesoro;
		public Sitio tesoro;
		public long tesoroHasta;
		public int tesoroGuardianes;
		/** El último día que cobró el premio grande del globo de carga y el de Los esbirros (ver Carga y Juegos). */
		public long diaGlobo;
		public long diaEsbirros;
		/** El día de su último rumor y el que está siguiendo, o null (ver Rumores). De cada mazmorra, el día en que cobró por vencer a su jefe (ver JefeMazmorra). */
		public long diaRumor;
		public Rumores.Rumor rumor;
		public Map<String, Long> jefes = new TreeMap<>();
		/** El Casino: premio apuntado y sin entregar, el día de la última tirada gratis y las ventanas que ya ha visto (ver Suerte). */
		public int suertePremio;
		public int suerteFichas;
		public String suerteObjeto;
		public int suerteCuantos;
		public long suerteGratis;
		/** Tiradas gratis para las tragaperras, de la Calvomática. */
		public int suerteTiradas;
		public boolean suerteVista;
		/** Las tiradas en la Megaloot sin un premio épico o mejor, y las máquinas del Casino cuya ventana ya ha visto (ver Megaloot y Maquinas). */
		public int megalootSin;
		public Set<String> maquinasVistas = new HashSet<>();
		/** Las veces que ha entrado, hasta que Ivy deja de presentarse (ver Bienvenida). */
		public int presentaciones;
		/** La última actualización de la que conoce las novedades (ver Novedades). */
		public String novedades;
		/** El último día que leyó un evento o un consejo al entrar, y cuántos lleva (ver Consejos). */
		public long diaConsejo;
		public int consejos;
		/** Lo que ha leído en el chat de lo que se puede hacer, los minutos que llevaba jugados la última vez y lo que ya ha probado. */
		Map<String, Consejos.Leido> consejosLeidos = new HashMap<>();
		int consejoEn;
		Set<String> probados = new HashSet<>();
		/** Si tiene el baúl entero, y cuántas veces lo ha ampliado (ver Baul). */
		public boolean baul;
		public int baulPasos;
		/** Ha pedido no salir en el mapa de sus amigos. */
		public boolean ocultoEnMapa;
		/** Los tipos de avisos que ha silenciado y, si los ha silenciado todos durante una hora, hasta cuándo (ver Notificaciones). */
		Set<String> silenciados = new TreeSet<>();
		long silencioHasta;
		/** Los amigos que no ven dónde está (ver Amigos). */
		Set<UUID> escondidos = new HashSet<>();
		/** Sus amigos. Siempre lo son los dos: cada uno está en la lista del otro (ver Amistades). */
		Set<UUID> amistades = new HashSet<>();
		/** Cuándo salió del servidor por última vez, y la skin que llevaba: lo que ven de él sus amigos mientras no está (ver Amistades y Pieles). */
		long visto;
		String piel;
		boolean pielFina;
		/** Las solicitudes de amistad, con la hora: las que tiene por contestar, las que ha enviado y las que ha rechazado. */
		Map<UUID, Long> solicitudes = new HashMap<>();
		Map<UUID, Long> pedidas = new HashMap<>();
		Map<UUID, Long> rechazadas = new HashMap<>();
		/** A quién prefirió no añadir cuando la amistad no se pedía. Solo se lee al repartir la lista de entonces (ver Amistades.repartir). */
		Set<UUID> descartados = new HashSet<>();
		/** Lo comprado para lucirlo y lo que lleva puesto; sin nada, la entrada es la clásica y no hay título (ver Caprichos). */
		public Set<String> entradas = new TreeSet<>();
		public String entrada;
		public Set<String> titulos = new TreeSet<>();
		public String titulo;
		/** El rango de vecino más alto que ha alcanzado y cobrado, o 0 (ver Rango). */
		int rango;
		/** Monedas aportadas a la Gran Calva y a las obras que han venido después (ver Monumento). */
		int aportado;
		Map<String, Integer> aportes = new TreeMap<>();
		/** Los de las criaturas que ha ayudado a vencer (ver Caza). */
		public Set<String> trofeos = new TreeSet<>();
		/** Las piezas del botín del Rey Creeper que ha conseguido y las victorias que lleva desde la última (ver Botin). */
		Set<String> botin = new TreeSet<>();
		int sinPieza;
		/** Dónde ha puesto la miniatura de cada obra y cada trofeo; los que no están aquí los tiene guardados (ver Miniaturas). */
		public Map<String, Sitio> miniaturas = new TreeMap<>();
		/** Lo que tiene expuesto en sus parcelas: mientras está aquí, no está en ningún otro sitio (ver Expositor). */
		Map<String, Expositor.Expuesto> expuestos = new TreeMap<>();
		/** Su aspecto, para su figura junto a la estatua (ver Recompensas). */
		public String aspecto;
		public String firma;
		/** Monedas que otros le han regalado en {@link #diaRecibo}. */
		public int recibidas;
		public long diaRecibo;
		/** Lo que ha pasado mientras no estaba, para contárselo al volver. */
		List<String> avisos = new ArrayList<>();
		/** Lo mismo, para la campana de «Mi perfil» (ver Buzon). */
		List<Buzon.Recado> buzon = new ArrayList<>();
		/** Lo que otros pagan por su derrota, o null (ver SeBusca). */
		SeBusca.Cartel cartel;
		/** Minutos de juego activo, o -1 si aún no se han medido (ver Economia). */
		int activo = -1;
		/** El momento de su primera entrada, en milisegundos, o 0 si aún no se ha mirado (ver Antiguedad). */
		long alta;
		/** Quién le habló del servidor, o null, si ya se ha cobrado por ello y si se le ha preguntado al entrar; y a quiénes ha traído, con el momento en que cobró por cada uno, o 0. Los teléfonos de lata, un bit por color: ganados y recibidos (ver Invitados). */
		UUID invitador;
		boolean invitadorPagado;
		boolean invitadoPreguntado;
		Map<UUID, Long> invitados = new HashMap<>();
		int latas;
		int latasDadas;
		/** Lo que ha entregado a otros jugadores menos lo que ha recibido de ellos (ver Traspasos). */
		int entregadas;
		/** Lo que ha pagado y lo que ha cobrado por artículos y encargos de otros jugadores en {@link #diaTratos} (ver Traspasos). */
		int comprado;
		int cobrado;
		long diaTratos;
		/** Si hay una tirada de la Calvomática a medias, las que llevaba antes sin premio dorado; si no, null. */
		Integer tirada;
		/** Cuántas eran, si se pagaron varias seguidas. */
		int tiradas;
		/** Las veces que ha reclamado una parcela gratuita en {@link #diaReclamo}. */
		int reclamos;
		long diaReclamo;
		/** Su cuenta de Discord vinculada, o null, y si ya ha cobrado por vincularla (ver Vinculos). */
		Vinculos.Enlace discord;
		boolean premioDiscord;
		/** Quién construye en sus parcelas y en sus bases (ver Bases). Ser amigos no da este permiso. Conserva en el archivo el nombre de antes, como {@link Titulo#permisos}. */
		@SerializedName("amigos")
		Set<UUID> permisos = new HashSet<>();
		/** El último día que cobró por construir, y lo que lleva para la próxima vez: milisegundos y bloques (ver Jornal). */
		long jornal;
		int jornalTiempo;
		int jornalBloques;
		/** Las visitas a sus parcelas que aún no sabe, o null (ver Paseo). */
		Paseo.Visitas visitas;
	}

	private static final class Datos {
		Map<Integer, Titulo> parcelas = new TreeMap<>();
		Map<UUID, String> nombres = new HashMap<>();
		Map<UUID, Integer> calvas = new HashMap<>();
		Set<UUID> kits = new HashSet<>();
		Map<UUID, Cuenta> cuentas = new HashMap<>();
		/** Qué dibujo de la azotea de espera está puesto en el mundo. */
		String espera;
		/** Sitios del mundo salvaje ya generados (ver Salvaje). */
		List<Long> salidas = new ArrayList<>();
		/** Lo que hay a la venta entre jugadores, de lo más antiguo a lo más nuevo. */
		List<Puestos.Venta> ventas = new ArrayList<>();
		/** Lo que buscan los jugadores, también de lo más antiguo a lo más nuevo (ver SeCompra). */
		List<SeCompra.Pedido> pedidos = new ArrayList<>();
		/** Monedas que nacen y desaparecen cada semana, por motivos; la clave es el día en que empieza. */
		TreeMap<Long, Map<String, Integer>> semanas = new TreeMap<>();
		/** La Gran Calva y las obras que han venido después. */
		Monumento.Estado monumento = new Monumento.Estado();
		Map<String, Monumento.Estado> obras = new TreeMap<>();
		Marcador.Estado juegos = new Marcador.Estado();
		Semana.Comun comun = new Semana.Comun();
		/** El lunes de la semana en que se estrenó la historia semanal, o 0 (ver Serie). */
		long estreno;
		Concurso.Estado concurso = new Concurso.Estado();
		Caza.Estado caza = new Caza.Estado();
		/** El bote de las tragaperras, con decimales. */
		double bote = Suerte.BOTE;
		/** De cada cuenta de Bedrock unida, la de Java con la que juega (ver Cuentas). */
		Map<UUID, Cuentas.Java> unidas = new HashMap<>();
		/** Las cuentas de Discord que ya han dado el premio por vincularse, también las desvinculadas (ver Vinculos). */
		Set<String> premiosDiscord = new HashSet<>();
		/** Si la lista que daba a la vez amistad y permiso para construir ya se ha repartido entre las dos (ver Amistades.repartir). */
		boolean amistades;
	}

	private static Datos datos = new Datos();
	private static final int COPIAS = 14;
	private static final int RECLAMOS_AL_DIA = 3;
	/** Semanas de recuento de monedas que se conservan. */
	private static final int SEMANAS = 12;
	private static Path archivo;

	private Parcelas() {
	}

	/** @return si el mundo se estrena ahora */
	public static boolean cargar(MinecraftServer servidor) {
		archivo = servidor.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/datos.json");
		datos = new Datos();
		if (!Files.exists(archivo)) {
			// Si hay copias, este mundo tuvo dueños: seguir dejaría libres las parcelas de todos.
			if (Files.exists(archivo.resolveSibling("copias"))) {
				throw new IllegalStateException("Falta " + archivo + "; restaura una de las que hay en la carpeta copias antes de arrancar");
			}
			datos.amistades = true;
			CalvosCraft.LOG.info("Mundo sin parcelas con dueño: empieza de cero");
			return true;
		}
		// Si el archivo está dañado, arrancar en blanco regalaría las parcelas de todos: mejor no arrancar.
		try (Reader r = Files.newBufferedReader(archivo)) {
			Datos leidos = GSON.fromJson(r, Datos.class);
			if (leidos == null) {
				throw new IOException("archivo vacío");
			}
			datos = leidos;
			devolverVuelo();
		} catch (IOException | RuntimeException e) {
			throw new IllegalStateException("No se puede leer " + archivo + "; restaura una de las que hay en la carpeta copias antes de arrancar", e);
		}
		copiar();
		CalvosCraft.LOG.info("Datos conservados: {} parcelas con dueño, {} jugadores y {} cuentas de monedas",
			datos.parcelas.size(), datos.nombres.size(), datos.cuentas.size());
		return false;
	}

	/** En las parcelas ya se vuela gratis: lo que quedaba por gastar se devuelve a lo que costó, 300 monedas la hora. */
	private static void devolverVuelo() {
		for (Cuenta c : datos.cuentas.values()) {
			c.monedas += (c.vuelo * 300 + 3599) / 3600;
			c.vuelo = 0;
		}
	}

	/** Una copia por día de quién tiene qué, por si algún día hay que volver atrás. */
	private static void copiar() {
		Path carpeta = archivo.resolveSibling("copias");
		try {
			Files.createDirectories(carpeta);
			Files.copy(archivo, carpeta.resolve("datos-" + LocalDate.now() + ".json"), StandardCopyOption.REPLACE_EXISTING);
			List<Path> copias;
			try (Stream<Path> s = Files.list(carpeta)) {
				copias = s.sorted(Comparator.reverseOrder()).toList();
			}
			for (Path vieja : copias.subList(Math.min(COPIAS, copias.size()), copias.size())) {
				Files.delete(vieja);
			}
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se ha podido hacer la copia diaria de las parcelas", e);
		}
	}

	static List<Puestos.Venta> ventas() {
		return datos.ventas;
	}

	static List<SeCompra.Pedido> pedidos() {
		return datos.pedidos;
	}

	static Map<UUID, Cuentas.Java> unidas() {
		return datos.unidas;
	}

	static Set<String> premiosDiscord() {
		return datos.premiosDiscord;
	}

	static List<Long> salidas() {
		return datos.salidas;
	}

	public static void guardar() {
		Guardado.apuntar(archivo, () -> GSON.toJson(datos));
	}

	public static Titulo titulo(int id) {
		return datos.parcelas.get(id);
	}

	/** Las parcelas de un jugador, de la más pequeña a la más grande. */
	public static List<Plano.Parcela> de(UUID jugador) {
		return datos.parcelas.entrySet().stream()
			.filter(e -> e.getValue().dueno.equals(jugador)).map(e -> Plano.PARCELAS.get(e.getKey() - 1)).sorted(Comparator.comparing(Plano.Parcela::tamano)).toList();
	}

	/** El tamaño que le toca conseguir ahora, o null si ya las tiene todas. */
	public static Plano.Tamano siguiente(UUID jugador) {
		List<Plano.Tamano> tiene = de(jugador).stream().map(Plano.Parcela::tamano).toList();
		return Arrays.stream(Plano.Tamano.values()).filter(t -> !tiene.contains(t)).findFirst().orElse(null);
	}

	public static boolean libre(Plano.Parcela p) {
		return !datos.parcelas.containsKey(p.id()) && !Vaciado.enMarcha(p) && Obras.disponible(p);
	}

	/** Por qué este jugador no puede quedarse esta parcela ahora mismo, o null si puede. */
	public static String pega(UUID jugador, Plano.Parcela p) {
		if (!libre(p)) {
			return "&fEsta parcela no está libre.";
		}
		String turno = turno(jugador, p.tamano());
		return turno != null ? turno : falta(jugador, p.tamano().precio, "para una " + p.tamano().nombre);
	}

	/** Por qué no le toca una de ese tamaño, o null si le toca. */
	static String turno(UUID jugador, Plano.Tamano t) {
		Plano.Tamano toca = siguiente(jugador);
		if (toca == null) {
			return "&fYa tienes las tres parcelas.";
		}
		if (t != toca) {
			return t.ordinal() < toca.ordinal() || de(jugador).stream().anyMatch(q -> q.tamano() == t)
				? "&fYa tienes una " + t.nombre + ". La siguiente es la " + toca.nombre + "." : "&fEsta parcela es " + t.nombre + ". Antes necesitas la " + toca.nombre + ".";
		}
		if (t.precio == 0 && sinReclamos(jugador)) {
			return "&fHoy ya has reclamado " + RECLAMOS_AL_DIA + " parcelas. Mañana podrás elegir otra.";
		}
		return null;
	}

	/** Lo que le falta para pagar ese precio, o null si le llega. */
	static String falta(UUID jugador, int precio, String para) {
		int falta = precio - cuenta(jugador).monedas;
		return falta > 0 ? "&fTe faltan &e¤" + Texto.numero(falta) + " &f" + para + ". Consíguelas con &dIvy &fo en el &aMercado&f." : null;
	}

	/** Cada parcela que se deja hay que vaciarla, y cada una que se reclama se anuncia: se puede cambiar de opinión, pero no sin parar. */
	private static int reclamosHoy(UUID id) {
		Cuenta c = cuenta(id);
		return c.diaReclamo == Economia.hoy() ? c.reclamos : 0;
	}

	static boolean sinReclamos(UUID id) {
		return reclamosHoy(id) >= RECLAMOS_AL_DIA;
	}

	static void apuntarReclamo(UUID id) {
		int antes = reclamosHoy(id);
		cambiar(id, c -> {
			c.reclamos = antes + 1;
			c.diaReclamo = Economia.hoy();
		});
	}

	public static Plano.Parcela primeraLibre(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t && libre(p)).findFirst().orElse(null);
	}

	public static long libres(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t && libre(p)).count();
	}

	public static void asignar(Plano.Parcela p, UUID dueno) {
		datos.parcelas.put(p.id(), nuevo(dueno));
		guardar();
	}

	/** Con los mismos permisos que en las que ya tiene. */
	private static Titulo nuevo(UUID dueno) {
		Titulo t = new Titulo();
		t.dueno = dueno;
		t.creativa = true;
		de(dueno).forEach(otra -> t.permisos.addAll(titulo(otra.id()).permisos));
		t.permisos.addAll(cuenta(dueno).permisos);
		return t;
	}

	/** Las monedas y la parcela cambian de manos a la vez. @param cobra lo que recibe quien vende; el resto desaparece del juego. @param aviso para quien vende si no está, o null */
	static void vender(Plano.Parcela p, UUID comprador, int precio, int cobra, String aviso) {
		Cuenta vende = datos.cuentas.computeIfAbsent(titulo(p.id()).dueno, k -> new Cuenta());
		Cuenta compra = datos.cuentas.computeIfAbsent(comprador, k -> new Cuenta());
		compra.monedas -= precio;
		vende.monedas += cobra;
		// Solo cuenta la diferencia con el precio de la ciudad (ver Traspasos.impideVenta), y se guarda a la vez que lo demás.
		compra.entregadas += precio - p.tamano().precio;
		vende.entregadas -= precio - p.tamano().precio;
		if (aviso != null) {
			vende.avisos.add(aviso);
		}
		anotar("Comisión de las parcelas", cobra - precio);
		Titulo t = nuevo(comprador);
		t.porVaciar = true;
		datos.parcelas.put(p.id(), t);
		guardar();
	}

	public static void liberar(Plano.Parcela p) {
		datos.parcelas.remove(p.id());
		guardar();
	}

	/** El permiso para construir vale en todas las parcelas y en todas las bases del dueño. No depende de que sean amigos (ver Amistades). */
	static void permitir(UUID dueno, UUID quien) {
		de(dueno).forEach(p -> titulo(p.id()).permisos.add(quien));
		cambiar(dueno, c -> c.permisos.add(quien));
	}

	/** @return si lo tenía */
	static boolean retirar(UUID dueno, UUID quien) {
		boolean tenia = false;
		for (Plano.Parcela p : de(dueno)) {
			tenia |= titulo(p.id()).permisos.remove(quien);
		}
		tenia |= datos.cuentas.containsKey(dueno) && datos.cuentas.get(dueno).permisos.remove(quien);
		if (tenia) {
			guardar();
		}
		return tenia;
	}

	/** Quiénes construyen con él. */
	static Set<UUID> permitidos(UUID dueno) {
		Set<UUID> ids = new HashSet<>(cuenta(dueno).permisos);
		de(dueno).forEach(p -> ids.addAll(titulo(p.id()).permisos));
		return ids;
	}

	/** Si ese jugador puede construir en las parcelas y en las bases del dueño. */
	static boolean permite(UUID dueno, UUID quien) {
		return cuenta(dueno).permisos.contains(quien) || de(dueno).stream().anyMatch(p -> titulo(p.id()).permisos.contains(quien));
	}

	public static boolean puede(int id, UUID jugador) {
		Titulo t = datos.parcelas.get(id);
		return t != null && !t.porVaciar && (t.dueno.equals(jugador) || t.permisos.contains(jugador));
	}

	/** Los que han dado permiso a alguien alguna vez. */
	static Set<UUID> conPermisos() {
		Set<UUID> l = new HashSet<>();
		datos.cuentas.forEach((id, c) -> {
			if (!c.permisos.isEmpty()) {
				l.add(id);
			}
		});
		datos.parcelas.values().stream().filter(t -> t.dueno != null && !t.permisos.isEmpty()).forEach(t -> l.add(t.dueno));
		return l;
	}

	/** Lo que cambia a dos jugadores a la vez, o a todos: se guarda una sola vez. */
	static void cambiarVarios(Consumer<Function<UUID, Cuenta>> cambio) {
		cambio.accept(id -> datos.cuentas.computeIfAbsent(id, k -> new Cuenta()));
		guardar();
	}

	/** @return true la primera vez, para repartir la lista de antes */
	static boolean porRepartir() {
		return !datos.amistades;
	}

	static void repartida() {
		datos.amistades = true;
	}

	public static void recordar(UUID id, String nombre) {
		String antes = datos.nombres.put(id, nombre);
		if (nombre.equals(antes)) {
			return;
		}
		guardar();
		if (antes != null) { // Ha cambiado de nombre: lo demás lo pregunta cada vez, pero esto ya está escrito.
			de(id).forEach(p -> Entradas.escribir(Comandos.ciudad(), p, nombre));
			Ganadores.renombrar(id, nombre);
		}
	}

	/** El nombre de alguien que quizá no haya entrado nunca; si ya se conoce, no cambia. */
	static void conocer(UUID id, String nombre) {
		datos.nombres.putIfAbsent(id, nombre);
	}

	public static String nombre(UUID id) {
		return datos.nombres.getOrDefault(id, "desconocido");
	}

	/** El nombre de cada cuenta que ha entrado en el servidor. Solo para leer. */
	static Map<UUID, String> jugadores() {
		return Collections.unmodifiableMap(datos.nombres);
	}

	/** El de quien haya entrado alguna vez en el servidor. */
	static Optional<GameProfile> perfil(UUID id) {
		return Optional.ofNullable(id).map(datos.nombres::get).map(n -> new GameProfile(id, n));
	}

	/**
	 * Solo el nombre completo: «Nkrow» es la cuenta de Java y «.Nkrow», la de Bedrock, que puede ser de otra persona. Si no está la que se
	 * ha escrito, {@link #ausente} propone la otra, pero nunca se elige sola. Si varias cuentas comparten nombre, gana la conectada.
	 */
	public static UUID buscar(String nombre) {
		UUID id = null;
		boolean igual = false;
		for (Map.Entry<UUID, String> e : datos.nombres.entrySet()) {
			if (!e.getValue().equalsIgnoreCase(nombre)) {
				continue;
			}
			if (CalvosCraft.servidor().getPlayerList().getPlayer(e.getKey()) != null) {
				return e.getKey();
			}
			if (id == null || !igual && e.getValue().equals(nombre)) {
				id = e.getKey();
				igual = e.getValue().equals(nombre);
			}
		}
		return id;
	}

	/** La cuenta de Bedrock que se llama igual, con su punto delante, o null. */
	static UUID deBedrock(String nombre) {
		return buscar("." + nombre);
	}

	/** Por qué no se encuentra a nadie con ese nombre, para enseñárselo a quien lo ha escrito. */
	static String ausente(String nombre) {
		if (nombre.isBlank()) {
			return "Escribe un nombre.";
		}
		String n = Escritura.limpio(nombre);
		UUID otra = deBedrock(nombre);
		return otra == null ? "Nadie con el nombre &e" + n + "&c ha entrado en el servidor. Revisa cómo se escribe."
			: "No hay ninguna cuenta de Java llamada &e" + n + "&c. Si buscas la de Bedrock, escribe &e" + nombre(otra) + "&c, con el punto.";
	}

	/** Los que se proponen al escribir: el de Bedrock deja de salir cuando ya está completo el mismo nombre de Java. */
	static List<String> nombres(String escrito) {
		boolean completo = !escrito.isEmpty() && datos.nombres.values().stream().anyMatch(escrito::equalsIgnoreCase);
		return datos.nombres.values().stream().filter(n -> !completo || !n.equalsIgnoreCase("." + escrito)).distinct().sorted().toList();
	}

	/** true solo la primera vez que se pide para este jugador. */
	public static boolean estrenarKit(UUID id) {
		boolean nuevo = datos.kits.add(id);
		if (nuevo) {
			guardar();
		}
		return nuevo;
	}

	private static final Cuenta VACIA = new Cuenta();

	/** Solo para leer. */
	public static Cuenta cuenta(UUID id) {
		return datos.cuentas.getOrDefault(id, VACIA);
	}

	public static void cambiar(UUID id, Consumer<Cuenta> cambio) {
		cambio.accept(datos.cuentas.computeIfAbsent(id, k -> new Cuenta()));
		guardar();
	}

	/** Para apuntar lo que no merece escribir el archivo cada vez: se guarda con el siguiente cambio, o al salir. */
	static Cuenta paraApuntar(UUID id) {
		return datos.cuentas.computeIfAbsent(id, k -> new Cuenta());
	}

	/** Se guarda con el siguiente cambio, o al salir: no merece escribir el archivo cada minuto. */
	static void sumarMinuto(UUID id) {
		datos.cuentas.computeIfAbsent(id, k -> new Cuenta()).activo++;
	}

	static double bote() {
		return Math.max(Suerte.BOTE, datos.bote); // El guardado puede venir de cuando empezaba con menos.
	}

	/** Se guarda con el siguiente cambio. */
	static void bote(double monedas) {
		datos.bote = monedas;
	}

	static Marcador.Estado juegos() {
		return datos.juegos;
	}

	static Caza.Estado caza() {
		return datos.caza;
	}

	static Concurso.Estado concurso() {
		return datos.concurso;
	}

	static Semana.Comun comun() {
		return datos.comun;
	}

	static long estreno() {
		return datos.estreno;
	}

	static void estrenar(long lunes) {
		datos.estreno = lunes;
		guardar();
	}

	static List<UUID> cuentas() {
		return List.copyOf(datos.cuentas.keySet());
	}

	/** Monedas para varios a la vez, guardando una sola vez. */
	static void repartir(Map<UUID, Integer> cuantas, String motivo) {
		cuantas.forEach((id, n) -> {
			datos.cuentas.computeIfAbsent(id, k -> new Cuenta()).monedas += n;
			anotar(motivo, n);
		});
		guardar();
	}

	static int enviadoHoy(UUID id) {
		Cuenta c = cuenta(id);
		return c.diaEnvio == Economia.hoy() ? c.enviadas : 0;
	}

	static int recibidoHoy(UUID id) {
		Cuenta c = cuenta(id);
		return c.diaRecibo == Economia.hoy() ? c.recibidas : 0;
	}

	static void apuntarEnvio(UUID id, UUID para, int n) {
		apuntarRecibido(para, n);
		apuntarEnviado(id, n);
	}

	static void apuntarRecibido(UUID id, int n) {
		int antes = recibidoHoy(id);
		cambiar(id, c -> {
			c.recibidas = antes + n;
			c.diaRecibo = Economia.hoy();
		});
	}

	static void apuntarEnviado(UUID id, int n) {
		int antes = enviadoHoy(id);
		cambiar(id, c -> {
			c.enviadas = antes + n;
			c.diaEnvio = Economia.hoy();
		});
	}

	/** Cobra si hay bastante; si no, no toca nada. */
	public static boolean pagar(UUID id, int precio, String destino) {
		if (cuenta(id).monedas < precio) {
			return false;
		}
		anotar(destino, -precio);
		cambiar(id, c -> c.monedas -= precio);
		return true;
	}

	/** Para el recuento semanal: positivas las que se crean y negativas las que desaparecen. Lo que va de un jugador a otro no se anota. Se guarda con el siguiente cambio. */
	static void anotar(String motivo, int monedas) {
		if (motivo != null && monedas != 0) {
			datos.semanas.computeIfAbsent(Economia.semana(), k -> new TreeMap<>()).merge(motivo, monedas, Integer::sum);
			while (datos.semanas.size() > SEMANAS) {
				datos.semanas.pollFirstEntry();
			}
		}
	}

	/** Lo anotado esa semana, contando hacia atrás desde la de hoy. */
	static Map<String, Integer> semana(int hace) {
		return datos.semanas.getOrDefault(Economia.semana() - 7L * hace, Map.of());
	}

	static Monumento.Estado obra(Monumento m) {
		return m == Monumento.CALVA ? datos.monumento : datos.obras.computeIfAbsent(m.clave, k -> new Monumento.Estado());
	}

	/** Cuántos han recogido el regalo diario en los últimos siete días. */
	static int activos() {
		return (int) datos.cuentas.values().stream().filter(c -> c.dia > Economia.hoy() - 7).count();
	}

	/** Las monedas de quienes han recogido el regalo diario desde ese día, de menos a más. */
	static int[] saldos(long desde) {
		return datos.cuentas.values().stream().filter(c -> c.dia >= desde).mapToInt(c -> c.monedas).sorted().toArray();
	}

	private static int aportado(Cuenta c, Monumento m) {
		return m == Monumento.CALVA ? c.aportado : c.aportes.getOrDefault(m.clave, 0);
	}

	/** Las monedas que ha puesto en esa obra. */
	static int aportado(UUID id, Monumento m) {
		return aportado(cuenta(id), m);
	}

	static void aportar(UUID id, Monumento m, int n) {
		cambiar(id, c -> {
			if (m == Monumento.CALVA) {
				c.aportado += n;
			} else {
				c.aportes.merge(m.clave, n, Integer::sum);
			}
		});
	}

	/** Quienes más han aportado a esa obra, de más a menos. */
	static List<Map.Entry<UUID, Integer>> mecenas(Monumento m, int cuantos) {
		return datos.cuentas.entrySet().stream().map(e -> Map.entry(e.getKey(), aportado(e.getValue(), m))).filter(e -> e.getValue() > 0)
			.sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).limit(cuantos).toList();
	}

	/** Quién ha puesto en ese sitio su miniatura de esa obra, o null. */
	static UUID conMiniatura(String clave, Sitio donde) {
		return datos.cuentas.entrySet().stream().filter(e -> donde.equals(e.getValue().miniaturas.get(clave))).map(Map.Entry::getKey).findFirst().orElse(null);
	}

	static boolean salaDeEspera(String version) {
		return version.equals(datos.espera);
	}

	static void guardarSalaDeEspera(String version) {
		datos.espera = version;
		guardar();
	}

	/** A quienes se busca (ver SeBusca). */
	static List<UUID> conCartel() {
		return datos.cuentas.entrySet().stream().filter(e -> e.getValue().cartel != null).map(Map.Entry::getKey).toList();
	}

	public static int sumarCalva(UUID id) {
		int total = datos.calvas.merge(id, 1, Integer::sum);
		guardar();
		return total;
	}

	public static List<Map.Entry<UUID, Integer>> topCalvas() {
		return datos.calvas.entrySet().stream().sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed()).limit(10).toList();
	}
}
