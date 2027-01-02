package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.ciudad.SalaSuerte;
import gg.calvos.craft.ciudad.SonidoSuerte;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * La rueda y las tragaperras del Casino; los demás juegos, en {@link Casino}. Se juega solo con monedas del juego. Lo que se ve está en {@link SalaSuerte}.
 * El resultado se sortea al pagar, con la misma probabilidad para cada gajo y para cada cara de los carretes, y el dibujo para donde ha caído. El premio queda apuntado desde ese momento: si el jugador se va o el servidor se corta, lo recibe igual.
 */
public final class Suerte {
	static final int PRECIO_RUEDA = 50;
	/** Los gajos, en el sentido de las agujas del reloj: monedas, o una de estas dos cosas. */
	private static final int FICHA = -1, OTRA = -2;
	static final int[] GAJOS = {250, 10, 25, -1, 10, 50, 10, 0, -1, 0, 10, 25, 100, 10, 25, -2};
	/** Las tiradas de la Calvomática que da su gajo. */
	private static final int TIRADAS_FICHA = 3;
	/** En las tragaperras, La Veta y La Caída sale por sorpresa una tirada de la Calvomática cada tantas monedas apostadas, de media: una de cada 25 jugadas de ¤50 y una de cada 125 de ¤10. */
	private static final int SORPRESA = 1250;

	/** Las doce caras de cada carrete, por el puesto de su símbolo en {@link Tema}. */
	static final int[][] CARRETES = {
		{0, 5, 3, 4, 0, 5, 4, 1, 5, 3, 4, 2},
		{0, 4, 2, 5, 3, 4, 5, 1, 5, 4, 5, 3},
		{0, 5, 4, 3, 4, 2, 4, 1, 4, 3, 5, 2}
	};
	/** Cuántas veces la apuesta pagan tres iguales y dos iguales. Tres coronas pagan el bote, siempre más que las demás. Lo comprueba herramientas/pruebas/suerte.py. */
	private static final int[] TRES = {0, 40, 30, 14, 7, 4};
	private static final int[] DOS = {5, 1, 1, 1, 1, 0};

	/** Un premio que no son monedas: cabe siempre en un hueco del inventario. */
	private record Premio(Item item, int cuantos, String nombre) {
		String texto() {
			return this.cuantos == 1 ? this.nombre : this.cuantos + " " + this.nombre;
		}
	}

	private static Premio premio(Item item, int cuantos, String nombre) {
		return new Premio(item, cuantos, nombre);
	}

	/**
	 * Las máquinas que dan objetos: lo que toca con tres iguales y con dos, en el orden de los símbolos. Las coronas pagan con monedas en todas, y más de lo que vale vendido cualquier objeto.
	 * Vendido a Candela tiene que valer menos que la apuesta: lo comprueba herramientas/pruebas/suerte.py.
	 */
	private static final Map<String, Premio[][]> OBJETOS = Map.of(
		"materiales", new Premio[][] {
			{null, premio(Items.DIAMOND, 32, "diamantes"), premio(Items.EMERALD, 64, "esmeraldas"), premio(Items.GOLD_INGOT, 64, "lingotes de oro"), premio(Items.REDSTONE, 64, "polvos de redstone"), premio(Items.COAL, 64, "carbones")},
			{null, premio(Items.DIAMOND, 2, "diamantes"), premio(Items.EMERALD, 8, "esmeraldas"), premio(Items.GOLD_INGOT, 8, "lingotes de oro"), premio(Items.REDSTONE, 16, "polvos de redstone"), null}
		},
		"objetos", new Premio[][] {
			{null, premio(Items.ELYTRA, 1, "unos élitros"), premio(Items.SHULKER_SHELL, 8, "caparazones de shulker"), premio(Items.GOLDEN_APPLE, 8, "manzanas doradas"), premio(Items.EXPERIENCE_BOTTLE, 24, "frascos con experiencia"), premio(Items.ENDER_PEARL, 16, "perlas de ender")},
			{null, premio(Items.FIREWORK_ROCKET, 16, "cohetes"), premio(Items.SHULKER_SHELL, 1, "un caparazón de shulker"), premio(Items.GOLDEN_APPLE, 1, "una manzana dorada"), premio(Items.EXPERIENCE_BOTTLE, 3, "frascos con experiencia"), null}
		}
	);

	/** Cada estilo: lo que cuesta, sus símbolos y cómo suena. El aspecto está en herramientas/esculpir_tragaperras.py y el gesto de la figura, en {@link SalaSuerte}. */
	private record Tema(String clave, int apuesta, List<String> simbolos, SoundEvent golpe, SoundEvent casi, SoundEvent gana, SoundEvent grande, float tono, ParticleOptions chispa) {
	}

	private static final Map<String, Tema> TEMAS = Stream.of(
		new Tema("clasica", 10, List.of("coronas", "diamantes", "esmeraldas", "lingotes", "manzanas", "carbones"), SoundEvents.IRON_TRAPDOOR_CLOSE, null, null, null, 1, null),
		new Tema("animales", 10, List.of("coronas", "ajolotes", "zorros", "cerdos", "vacas", "gallinas"), SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundEvents.CHICKEN_EGG, SoundEvents.NOTE_BLOCK_COW_BELL.value(), SoundEvents.NOTE_BLOCK_BANJO.value(), 1, ParticleTypes.HAPPY_VILLAGER),
		new Tema("materiales", 25, List.of("coronas", "diamantes", "esmeraldas", "lingotes de oro", "polvos de redstone", "carbones"), SoundEvents.STONE_PLACE, SoundEvents.MINECART_RIDING, SoundEvents.AMETHYST_BLOCK_CHIME, SoundEvents.PLAYER_LEVELUP, 1.2F, ParticleTypes.ELECTRIC_SPARK),
		new Tema("objetos", 50, List.of("coronas", "élitros", "caparazones", "manzanas doradas", "frascos", "perlas de ender"), SoundEvents.END_PORTAL_FRAME_FILL, SoundEvents.ENDER_EYE_LAUNCH, SoundEvents.PLAYER_TELEPORT, SoundEvents.ENDER_DRAGON_GROWL, 1.1F, ParticleTypes.PORTAL),
		new Tema("creeper", 25, List.of("coronas", "creepers", "cargas de dinamita", "discos", "mecheros", "montones de pólvora"), SoundEvents.GRASS_BREAK, SoundEvents.CREEPER_PRIMED, SoundEvents.FIREWORK_ROCKET_BLAST, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, ParticleTypes.POOF),
		new Tema("oceano", 25, List.of("coronas", "corazones del mar", "nautilos", "tridentes", "peces globo", "algas"), SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, SoundEvents.PLAYER_SPLASH, SoundEvents.CONDUIT_ACTIVATE, 1.3F, ParticleTypes.SPLASH),
		new Tema("nether", 50, List.of("coronas", "estrellas del Nether", "lingotes de netherita", "varas de blaze", "piglins", "cristales de cuarzo"), SoundEvents.NETHER_BRICKS_PLACE, SoundEvents.FIRECHARGE_USE, SoundEvents.BLAZE_AMBIENT, SoundEvents.BLAZE_SHOOT, 1, ParticleTypes.FLAME)
	).collect(Collectors.toMap(Tema::clave, t -> t));

	private static final Map<String, String> NOMBRES = Map.of("clasica", "Clásica", "animales", "Granja", "materiales", "Mina", "objetos", "End", "creeper", "Creeper", "oceano", "Océano", "nether", "Nether");

	/** Con lo que empieza el bote, la parte de cada apuesta que se le suma y la apuesta que se lo lleva entero: con menos, la parte que toca. */
	static final int BOTE = 2500;
	private static final double AL_BOTE = 0.05;
	private static final int ENTERO = 50;
	/** Lo que se enseña el resultado antes de poder tirar otra vez. */
	private static final int ENSENA = 16, ENSENA_RUEDA = 50, LETRERO = 50, PAGO = 36;
	/** Hasta dónde se oye la rueda, en bloques: RUEDA en generar_sonidos_suerte.py. */
	private static final int OYEN_RUEDA = 16;
	/** Al principio los topes pasan más deprisa que los tics: hasta aquí van juntos, en rueda_giro. Después, cada uno suena en su sitio: rueda_tic_0 a 3, según la parte del tic. */
	private static final int SUELTA = 60;
	private static final double LEJOS = 7;

	private static final Map<SalaSuerte.Maquina, Tirada> TIRADAS = new LinkedHashMap<>();
	private static Tirada enRueda;
	private static final List<Cartel> CARTELES = new ArrayList<>();
	/** La máquina que ha tocado cada uno: la ventana juega en ella. */
	private static final Map<UUID, SalaSuerte.Maquina> TOCADA = new HashMap<>();

	private static final class Tirada {
		final UUID quien;
		/** Lo que sale: caras de los carretes o gajo. */
		final int[] sale;
		final int apuesta;
		final int monedas;
		final int fichas;
		final boolean bote;
		/** Lo que gana, si no son monedas. */
		final Premio premio;
		final boolean gratis;
		int t;
		boolean dado;
		/** La rueda gira otra vez cuando termine de enseñarse. */
		boolean repite;

		Tirada(UUID quien, int[] sale, int apuesta, int monedas, int fichas, boolean bote, Premio premio, boolean gratis) {
			this.quien = quien;
			this.sale = sale;
			this.apuesta = apuesta;
			this.monedas = monedas;
			this.fichas = fichas;
			this.bote = bote;
			this.premio = premio;
			this.gratis = gratis;
		}
	}

	/** @param dura en tics @param sube lo que sube mientras tanto, en bloques */
	private record Cartel(Globo globo, int hasta, int dura, double sube) {
	}

	private Suerte() {
	}

	// --- Al tocar ---------------------------------------------------------------------------------------------------

	/** Lo que hace un clic en ese bloque, o null si no es de la sala. */
	static Consumer<ServerPlayer> en(BlockPos p) {
		int x = p.getX(), y = p.getY(), z = p.getZ();
		if (SalaSuerte.rueda() == null || Math.abs(x) > 42 || z < 388 || z > 414) {
			return Casino.en(p);
		}
		for (SalaSuerte.Maquina m : SalaSuerte.maquinas()) {
			if (m.es(x, y, z)) {
				return j -> tocar(j, m, m.tabla(y));
			}
		}
		if (SalaSuerte.rueda().es(x, y, z)) {
			return Suerte::tocarRueda;
		}
		return SalaSuerte.bote().es(x, y, z) ? Suerte::ventanaBote : Casino.en(p);
	}

	/** @param tabla si ha sido en la tabla de los premios, que nunca juega */
	private static void tocar(ServerPlayer j, SalaSuerte.Maquina m, boolean tabla) {
		TOCADA.put(j.getUUID(), m);
		if (tabla || j.isShiftKeyDown() || !Parcelas.cuenta(j.getUUID()).suerteVista) {
			ventana(j, m);
		} else {
			tirar(j, m);
		}
	}

	/** Siempre pregunta antes de girar. Con la rueda en marcha, girar() dice que hay que esperar. */
	private static void tocarRueda(ServerPlayer j) {
		if (enRueda == null) {
			ventanaRueda(j);
		} else {
			girar(j);
		}
	}

	/** Desde el botón de la ventana. */
	static void jugar(ServerPlayer j) {
		SalaSuerte.Maquina m = TOCADA.get(j.getUUID());
		if (m == null || m.frente(1, 0).distanceTo(j.position()) > LEJOS) {
			j.sendSystemMessage(Texto.aviso("&eAcércate a una tragaperras y haz clic en ella."));
			return;
		}
		tirar(j, m);
	}

	/** /casino: junto a la rueda abre su ventana; desde otro sitio, señala el camino. */
	static void ir(ServerPlayer j) {
		if (SalaSuerte.rueda().frente(0, 0, 0).distanceTo(j.position()) < 24) {
			ventanaRueda(j);
			return;
		}
		if ("suerte".equals(Seguimiento.lugar(j))) {
			Seguimiento.dejar(j);
			j.sendSystemMessage(Descubre.camino("suerte", false));
			return;
		}
		Seguimiento.lugar(j, "suerte");
		j.sendSystemMessage(Descubre.camino("suerte", true));
	}

	private static void ensenar(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	// --- Pagar y cobrar -----------------------------------------------------------------------------------------------

	private static boolean juega(UUID id) {
		return Caja.abierta(id) != null || enRueda != null && enRueda.quien.equals(id) && !enRueda.dado || TIRADAS.values().stream().anyMatch(t -> t.quien.equals(id) && !t.dado);
	}

	private static boolean gratis(UUID id) {
		return Parcelas.cuenta(id).suerteGratis != Economia.hoy();
	}

	/** Si puede apostar eso ahora. Si no, le dice por qué en la barra, que se ve también con el chat oculto. */
	static boolean puede(ServerPlayer j, int precio) {
		String no = impide(j, precio);
		if (no == null) {
			return true;
		}
		ensenar(j, "&e" + no);
		String faltan = faltan(j, precio);
		if (faltan != null) {
			j.sendSystemMessage(Texto.aviso("&c" + faltan.replace("¤", "&e¤") + "&c para esta tirada. Consíguelas con Ivy o en el Mercado."));
			negar(j);
		}
		return false;
	}

	/** Por qué no puede apostar eso ahora, en una frase, o null si puede. */
	static String impide(ServerPlayer j, int precio) {
		if (!Sesion.iniciada(j) || j.isSpectator() || !j.isAlive()) {
			return "Ahora no puedes jugar";
		}
		if (juega(j.getUUID())) {
			return "Espera a que termine tu otra jugada";
		}
		devolver(j);
		String faltan = faltan(j, precio);
		return faltan == null ? null : faltan + " para apostar ¤" + precio;
	}

	/** «Te faltan ¤30», o null si le llegan las monedas. Nadie apuesta lo que no tiene. */
	static String faltan(ServerPlayer j, int precio) {
		int faltan = precio - Parcelas.cuenta(j.getUUID()).monedas;
		return faltan <= 0 ? null : (faltan == 1 ? "Te falta ¤" : "Te faltan ¤") + Texto.numero(faltan);
	}

	/** El mismo sonido que en las tiendas cuando no se puede comprar. */
	static void negar(ServerPlayer j) {
		Compras.sonar(j, false);
	}

	/** Cobra la apuesta y apunta el premio, en un solo cambio. @param vale si se paga con una tirada gratis de las tragaperras */
	static void cobrar(UUID id, String motivo, int precio, int monedas, int fichas, Premio premio, boolean vale) {
		if (precio > 0) {
			Parcelas.anotar(motivo, -precio);
		}
		Parcelas.cambiar(id, c -> {
			c.monedas -= precio;
			c.suerteTiradas -= vale ? 1 : 0;
			c.suertePremio += monedas;
			c.suerteFichas += fichas;
			if (premio != null) {
				c.suerteObjeto = BuiltInRegistries.ITEM.getKey(premio.item).toString();
				c.suerteCuantos = premio.cuantos;
			}
		});
	}

	/** Cuántas tiradas de la Calvomática da por sorpresa una jugada de esa apuesta: una o ninguna. Se sortea al pagar, aparte del premio. */
	static int sorpresa(int apuesta) {
		return Azar.SORTEO.nextInt(SORPRESA) < apuesta ? 1 : 0;
	}

	/** La enseña, ya entregada, al terminar la jugada. @param p dónde sale el letrero */
	static void ensenarSorpresa(UUID quien, Vec3 p, float rumbo) {
		cartel(CalvosCraft.servidor().overworld(), "&d&l+1 TIRADA GRATIS\n&fpara la Calvomática", 0.8F, p, rumbo);
		SonidoSuerte.sonar(p, quien, "rueda_otra", 0.7F, 1, SoundEvents.PLAYER_LEVELUP);
		ServerPlayer j = jugador(quien);
		if (j != null) {
			j.sendSystemMessage(hastaCalvomatica(j, Texto.aviso("&fLa máquina te regala &duna tirada gratis &fde la Calvomática. ")));
		}
	}

	/** El objeto que ha ganado en otro juego del Casino: lo entrega {@link #darObjeto}. */
	static void apuntar(UUID id, Item item, int cuantos) {
		Parcelas.cambiar(id, c -> {
			c.suerteObjeto = BuiltInRegistries.ITEM.getKey(item).toString();
			c.suerteCuantos = cuantos;
		});
	}

	/** Las monedas y las tiradas de la Calvomática apuntadas en otro juego del Casino. */
	static void entregar(UUID id, String motivo, int monedas, int fichas) {
		dar(id, motivo, monedas, fichas);
	}

	private static void dar(UUID id, String motivo, int monedas, int fichas) {
		if (monedas > 0) {
			Parcelas.anotar(motivo, monedas);
		}
		Parcelas.cambiar(id, c -> {
			c.monedas += monedas;
			c.fichas += fichas;
			c.suertePremio = Math.max(0, c.suertePremio - monedas);
			c.suerteFichas = Math.max(0, c.suerteFichas - fichas);
		});
	}

	/** El objeto apuntado, si lo hay: lo que no le cabe va a su baúl (ver Baul.entregar). Se guarda al momento, como en el mercado. */
	static void darObjeto(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		if (c.suerteCuantos == 0) {
			return;
		}
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(c.suerteObjeto));
		Baul.entregar(j, new ItemStack(item, c.suerteCuantos));
		Parcelas.cambiar(j.getUUID(), q -> {
			q.suerteObjeto = null;
			q.suerteCuantos = 0;
		});
		Mercado.asentar(j);
	}

	/** Si el servidor se cortó a media tirada: el premio ya estaba apuntado. */
	static void devolver(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		int monedas = c.suertePremio, fichas = c.suerteFichas;
		if (juega(j.getUUID())) {
			return;
		}
		if (c.suerteCuantos > 0) {
			String que = c.suerteCuantos + " × ";
			Component objeto = BuiltInRegistries.ITEM.getValue(Identifier.parse(c.suerteObjeto)).getName(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(c.suerteObjeto))));
			j.sendSystemMessage(Texto.aviso("&fAquí tienes tu premio del Casino: &e" + que).append(Texto.de("&e").append(objeto)));
			darObjeto(j);
		}
		if (monedas == 0 && fichas == 0) {
			return;
		}
		dar(j.getUUID(), "Premios del Casino", monedas, fichas);
		String tiradas = fichas == 0 ? "" : "&d" + (fichas == 1 ? "una tirada gratis" : fichas + " tiradas gratis") + " &fde la Calvomática";
		String que = monedas == 0 ? tiradas : "&e¤" + Texto.numero(monedas) + (fichas == 0 ? "" : " &fy " + tiradas);
		MutableComponent aviso = Texto.aviso("&fTu última tirada en el Casino se interrumpió. Aquí tienes tu premio: " + que + "&f." + (fichas == 0 ? "" : " "));
		j.sendSystemMessage(fichas == 0 ? aviso : hastaCalvomatica(j, aviso));
	}

	/** Sus tiradas se gastan allí, no desde cualquier sitio. */
	private static MutableComponent hastaCalvomatica(ServerPlayer j, MutableComponent aviso) {
		return aviso.append(Texto.boton("&a[Ir a la Calvomática]", "/calvomatica", "&7Una flecha te guía hasta allí"));
	}

	private static ServerPlayer jugador(UUID id) {
		return CalvosCraft.servidor().getPlayerList().getPlayer(id);
	}

	// --- Las tragaperras -----------------------------------------------------------------------------------------------

	/** Cuántas veces la apuesta paga esa línea; -1 es el bote. */
	static int paga(int a, int b, int c) {
		if (a == b && b == c) {
			return a == 0 ? -1 : TRES[a];
		}
		return a == b || a == c ? DOS[a] : b == c ? DOS[b] : 0;
	}

	/** El objeto que da esa línea, o null si paga en monedas o no tiene premio. */
	private static Premio premio(String tema, int[] l) {
		Premio[][] q = OBJETOS.get(tema);
		if (q == null) {
			return null;
		}
		int igual = l[0] == l[1] || l[0] == l[2] ? l[0] : l[1] == l[2] ? l[1] : 0;
		return q[l[0] == l[1] && l[1] == l[2] ? 0 : 1][igual];
	}

	private static int parte(int apuesta) {
		return (int) (Parcelas.bote() * Math.min(ENTERO, apuesta) / ENTERO);
	}

	private static void tirar(ServerPlayer j, SalaSuerte.Maquina m) {
		Tirada otra = TIRADAS.get(m);
		if (otra != null && !otra.quien.equals(j.getUUID())) {
			ensenar(j, "&eEsta máquina está en uso. Prueba en otra");
			return;
		}
		boolean gratis = Parcelas.cuenta(j.getUUID()).suerteTiradas > 0;
		int precio = gratis ? 0 : m.apuesta;
		if (otra != null || !puede(j, precio)) {
			return;
		}
		int[] sale = {Azar.SORTEO.nextInt(SalaSuerte.CARAS), Azar.SORTEO.nextInt(SalaSuerte.CARAS), Azar.SORTEO.nextInt(SalaSuerte.CARAS)};
		int[] linea = {CARRETES[0][sale[0]], CARRETES[1][sale[1]], CARRETES[2][sale[2]]};
		int veces = paga(linea[0], linea[1], linea[2]);
		Premio premio = premio(m.tema, linea);
		Parcelas.bote(Parcelas.bote() + m.apuesta * AL_BOTE);
		int monedas = veces < 0 ? parte(m.apuesta) : premio != null ? 0 : veces * m.apuesta;
		if (veces < 0) {
			Parcelas.bote(m.apuesta >= ENTERO ? BOTE : Math.max(BOTE, Parcelas.bote() - monedas));
		}
		int fichas = sorpresa(m.apuesta);
		cobrar(j.getUUID(), "Tragaperras", precio, monedas, fichas, premio, gratis);
		TIRADAS.put(m, new Tirada(j.getUUID(), sale, m.apuesta, monedas, fichas, veces < 0, premio, gratis));
		if (gratis) {
			int quedan = Parcelas.cuenta(j.getUUID()).suerteTiradas;
			ensenar(j, "&dTirada gratis. &f" + (quedan == 0 ? "Era la última" : quedan == 1 ? "Te queda 1" : "Te quedan " + quedan));
		}
		if (!gratis) {
			m.pagar(CalvosCraft.servidor().overworld(), j.getUUID(), paga(m.apuesta));
			cuenta(-m.apuesta, 0.8F, m.junto(1.1), m.rumbo());
		}
		m.tirar(sale);
		// Los mismos salga lo que salga: el resultado no se adelanta.
		SonidoSuerte.callar(j, "gana_" + m.tema, "grande_" + m.tema, "bote", "nada");
		SonidoSuerte.sonar(m.frente(1.3, 1), j.getUUID(), "palanca", 0.9F, 1, SoundEvents.LEVER_CLICK);
		SonidoSuerte.sonar(m.frente(1.7, 1), j.getUUID(), "giro_" + m.tema, 0.45F, 1, null);
	}

	private static void tick(SalaSuerte.Maquina m, Tirada t) {
		int n = t.t++;
		m.tick();
		Vec3 p = m.frente(1.7, 1);
		int ultimo = SalaSuerte.PARA[2];
		Tema tema = TEMAS.get(m.tema);
		int[] linea = {CARRETES[0][t.sale[0]], CARRETES[1][t.sale[1]], CARRETES[2][t.sale[2]]};
		for (int i = 0; i < 3; i++) {
			if (n == SalaSuerte.PARA[i]) {
				SonidoSuerte.sonar(p, t.quien, "para_" + m.tema, 0.8F, grado(MENORES.contains(m.tema) ? new int[] {0, 3, 7}[i] : new int[] {0, 4, 7}[i]), tema.golpe);
				// Con los dos primeros iguales, redoble hasta que para el tercero.
				if (i == 1 && linea[0] == linea[1]) {
					SonidoSuerte.sonar(p, t.quien, "tension", 0.5F, 1, SoundEvents.NOTE_BLOCK_BELL.value());
					if (tema.casi != null) {
						sonar(p, tema.casi, 0.3F, tema.tono);
						m.gesto(SalaSuerte.CASI);
					}
				}
			}
		}
		if (n == ultimo + 3) {
			ServerPlayer j = jugador(t.quien);
			if (t.premio != null && !t.dado && j != null) {
				darObjeto(j);
			}
			dar(t, "Premios de las tragaperras");
			resultado(m, t, tema);
			if (t.fichas > 0) {
				// Sin premio, donde saldría el suyo; si lo hay, encima de él.
				ensenarSorpresa(t.quien, m.frente(t.monedas == 0 && t.premio == null ? 2 : 2.75, 1.35), m.rumbo());
			}
		}
	}

	/** El bote y los tres símbolos que menos salen. */
	private static boolean grande(Tirada t) {
		int l = linea(t);
		return l >= 0 && l <= 3;
	}

	private static void resultado(SalaSuerte.Maquina m, Tirada t, Tema tema) {
		ServerPlayer j = jugador(t.quien);
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		if (j != null) {
			Curioseo.apuesta(j, t.apuesta, grande(t) ? t.apuesta * Curioseo.GRANDE : t.monedas, t.premio != null);
		}
		if (t.monedas == 0 && t.premio == null) {
			SonidoSuerte.sonar(m.frente(1.7, 1.1), t.quien, "nada", 0.6F, 1, SoundEvents.NOTE_BLOCK_BASS.value());
			if (j != null) {
				ensenar(j, t.fichas > 0 ? "&dUna tirada gratis &fde la Calvomática" : "&7Sin premio");
			}
			return;
		}
		Vec3 p = m.frente(1.7, 1.1), figura = m.frente(3.3, 0.7);
		boolean grande = grande(t), recupera = t.monedas > 0 && t.monedas == t.apuesta;
		SonidoSuerte.sonar(p, t.quien, t.bote ? "bote" : recupera ? "recupera" : (grande ? "grande_" : "gana_") + m.tema, grande ? 1 : 0.85F, 1, grande ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.NOTE_BLOCK_BELL.value());
		String que = t.premio != null ? t.premio.texto() : "¤" + Texto.numero(t.monedas);
		// Encima de los carretes: se ve de cerca y de lejos, y no tapa la línea que gana.
		if (t.premio == null && !t.bote) {
			cuenta(t.monedas, grande ? 1.3F : 1.1F, m.frente(2, 1.35), m.rumbo());
		} else {
			cartel(nivel, "&a&l" + (t.bote ? "+" + Texto.numero(t.monedas) + "¤\n&6&l¡BOTE!" : t.premio.cuantos == 1 ? "¡" + que.substring(0, 1).toUpperCase(Locale.ROOT) + que.substring(1) + "!" : "+" + que), t.bote ? 1.1F : 0.75F, m.frente(2, 1.35), m.rumbo());
		}
		if (j != null) {
			ensenar(j, t.premio != null ? "&aHas ganado &e" + que : t.monedas == t.apuesta && !t.gratis ? "&fRecuperas tus &e¤" + t.apuesta : "&aHas ganado &e" + que);
		}
		int cuantas = recupera ? 4 : grande ? 70 : 18;
		m.soltar(nivel, t.quien, caen(t), t.premio == null ? null : new ItemStack(t.premio.item));
		if (t.premio != null) {
			nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, t.premio.item), p.x, p.y, p.z, 12, 0.3, 0.25, 0.3, 0.16);
		}
		if (tema.chispa != null) {
			nivel.sendParticles(tema.chispa, figura.x, figura.y, figura.z, grande ? 80 : cuantas, 0.45, 0.35, 0.3, 0.04);
			SoundEvent voz = m.tema.equals("animales") ? voz(t) : null;
			sonar(p, voz != null ? voz : grande ? tema.grande : tema.gana, voz != null ? 0.7F : 0.25F, voz != null ? 1 : tema.tono);
		}
		m.gesto(grande ? SalaSuerte.GRANDE : SalaSuerte.GANA);
		if (grande) {
			nivel.sendParticles(ParticleTypes.FIREWORK, figura.x, figura.y, figura.z, 32, 0.2, 0.2, 0.2, 0.15);
		}
		String nombre = Parcelas.nombre(t.quien);
		if (t.bote) {
			Vec3 b = SalaSuerte.bote().frente(3, 1);
			monedas(nivel, b, 160);
			sonar(b, SoundEvents.TOTEM_USE, 0.6F, 1.2F);
			anunciar(t.quien, "&6&l¡BOTE! &f" + nombre + " se lleva &e&l¤" + Texto.numero(t.monedas) + " &fen las tragaperras ");
			Discord.ivy("🎰 **" + nombre + "** ha ganado el bote de las tragaperras: **" + Texto.numero(t.monedas) + " monedas**");
		} else if (linea(t) == 1) {
			anunciar(t.quien, "&b&l◆ &f" + nombre + " ha sacado &btres " + tema.simbolos.get(1) + " &fy gana &e" + (t.premio != null ? t.premio.texto() : "¤" + Texto.numero(t.monedas)) + " ");
		}
		if (grande) {
			// A las pantallas de la entrada. Los objetos se comparan por lo que habría pagado la línea en monedas.
			Item da = t.premio == null ? null : t.premio.item;
			int valor = t.premio == null ? t.monedas : TRES[linea(t)] * t.apuesta;
			Casino.celebrar(Ganadores.anotar(t.quien, t.bote ? "El bote" : "Tragaperras", da, da == null ? 0 : t.premio.cuantos, que, valor), da, m.frente(3.2, 0.9), m.rumbo(), false);
		}
	}

	/** Las monedas que se ven entrar. */
	private static int paga(int apuesta) {
		return apuesta >= 50 ? 3 : apuesta >= 25 ? 2 : 1;
	}

	/** Las piezas que se ven caer: más cuanto mayor es el premio. */
	private static int caen(Tirada t) {
		if (t.premio != null) {
			return Math.min(12, t.premio.cuantos);
		}
		return t.bote ? 28 : t.monedas <= t.apuesta ? paga(t.apuesta) : Math.min(24, 2 + (int) Math.round(3.5 * Math.log((double) t.monedas / t.apuesta) / Math.log(2)));
	}

	private static int linea(Tirada t) {
		int a = CARRETES[0][t.sale[0]];
		return a == CARRETES[1][t.sale[1]] && a == CARRETES[2][t.sale[2]] ? a : -1;
	}

	/** En la granja, el animal que ha dado el premio; null con las coronas. */
	private static SoundEvent voz(Tirada t) {
		int a = CARRETES[0][t.sale[0]], b = CARRETES[1][t.sale[1]], c = CARRETES[2][t.sale[2]];
		return switch (a == b || a == c ? a : b) {
			case 1 -> SoundEvents.AXOLOTL_IDLE_AIR;
			case 2 -> SoundEvents.FOX_AMBIENT;
			case 3 -> de("pig");
			case 4 -> de("cow");
			case 5 -> de("chicken");
			default -> null;
		};
	}

	static SoundEvent de(String animal) {
		return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity." + animal + ".ambient"));
	}

	private static void anunciar(UUID quien, String texto) {
		for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j) && (j.getUUID().equals(quien) || Notificaciones.quiere(j, Notificaciones.Tipo.JUGADORES))) {
				MutableComponent aviso = Component.empty().append(Texto.de(texto));
				j.sendSystemMessage(j.getUUID().equals(quien) ? aviso : aviso.append(Texto.boton("&8[&7Casino&8]", "/casino", "&7Muestra el camino")));
			}
		}
	}

	// --- La rueda --------------------------------------------------------------------------------------------------------

	static void girar(ServerPlayer j) {
		if (SalaSuerte.rueda().frente(0, 0, 0).distanceTo(j.position()) > 24) {
			ir(j);
			return;
		}
		if (enRueda != null) {
			ensenar(j, enRueda.quien.equals(j.getUUID()) ? "&eEspera a que termine tu tirada" : "&eLa rueda está girando. Espera a que pare");
			return;
		}
		boolean gratis = gratis(j.getUUID());
		int precio = gratis ? 0 : PRECIO_RUEDA;
		if (!puede(j, precio)) {
			return;
		}
		if (gratis) {
			Parcelas.cambiar(j.getUUID(), c -> c.suerteGratis = Economia.hoy());
		}
		empezar(j.getUUID(), precio);
	}

	private static void empezar(UUID id, int precio) {
		int gajo = Azar.SORTEO.nextInt(GAJOS.length), que = GAJOS[gajo];
		// «Otra vez» vale lo que una tirada si no llega a repetirse.
		int monedas = que == OTRA ? PRECIO_RUEDA : Math.max(0, que), fichas = que == FICHA ? TIRADAS_FICHA : 0;
		cobrar(id, "Rueda de la suerte", precio, monedas, fichas, null, false);
		if (precio > 0) {
			cuenta(-precio, 1.6F, SalaSuerte.rueda().frente(0, 1.6, 1.3), SalaSuerte.rueda().rumbo());
		}
		enRueda = new Tirada(id, new int[] {gajo}, PRECIO_RUEDA, monedas, fichas, false, null, false);
		// Se para en cualquier punto de su gajo.
		SalaSuerte.rueda().girar(-(gajo + (Azar.SORTEO.nextDouble() - 0.5) * 0.84) * 360 / GAJOS.length);
		ServerPlayer j = jugador(id);
		if (j != null) {
			SonidoSuerte.callar(j, "rueda_gana", "rueda_grande", "rueda_mayor", "nada");
		}
		enLaRueda("rueda_giro", 0.9F, 1, SoundEvents.TRIDENT_RIPTIDE_1.value());
	}

	private static void tickRueda() {
		Tirada t = enRueda;
		int n = t.t++;
		double golpe = SalaSuerte.rueda().tick(GAJOS.length);
		if (golpe >= 0 && n >= SUELTA) {
			enLaRueda("rueda_tic_" + Math.min(3, (int) (golpe * 4)), 1, 1, SoundEvents.NOTE_BLOCK_HAT.value());
		}
		if (n == SalaSuerte.GIRO + 6) {
			int que = GAJOS[t.sale[0]];
			ServerLevel nivel = CalvosCraft.servidor().overworld();
			ServerPlayer j = jugador(t.quien);
			Vec3 arriba = SalaSuerte.rueda().frente(0, 3.7, 1.3);
			if (que == OTRA && j != null && !t.dado) {
				// Lo apuntado era por si no llegaba a repetirse.
				t.dado = true;
				t.repite = true;
				Parcelas.cambiar(t.quien, c -> c.suertePremio = Math.max(0, c.suertePremio - PRECIO_RUEDA));
				cartel(nivel, "&a&l¡OTRA VEZ!", 2, arriba, SalaSuerte.rueda().rumbo());
				ensenar(j, "&aLa rueda gira otra vez, gratis");
				enLaRueda("rueda_otra", 0.9F, 1, SoundEvents.PLAYER_LEVELUP);
				return;
			}
			dar(t, "Premios de la rueda");
			if (j != null) {
				Recorrido.hecho(j, Recorrido.Sello.CASINO);
			}
			if (que == 0) {
				cartel(nivel, "&f&lSUERTE\n&fla próxima vez", 2, arriba, SalaSuerte.rueda().rumbo());
				if (j != null) {
					ensenar(j, "&7Suerte la próxima vez");
				}
				enLaRueda("nada", 0.8F, 1, SoundEvents.NOTE_BLOCK_BASS.value());
				return;
			}
			if (que == FICHA) {
				cartel(nivel, "&d&l" + TIRADAS_FICHA + " TIRADAS GRATIS\n&fpara la Calvomática", 2, arriba, SalaSuerte.rueda().rumbo());
			} else {
				cuenta(t.monedas, 2, arriba, SalaSuerte.rueda().rumbo());
			}
			if (j != null) {
				j.sendSystemMessage(que == FICHA
					? hastaCalvomatica(j, Texto.aviso("&fLa rueda te da &d" + TIRADAS_FICHA + " tiradas gratis&f. Úsalas en la Calvomática, en la plaza. "))
					: Texto.aviso("&fLa rueda te da &e¤" + t.monedas + "&f."));
			}
			monedas(nivel, SalaSuerte.rueda().frente(0, 3.8, 0.8), que == FICHA ? 40 : Math.min(140, 6 + t.monedas / 2));
			boolean grande = que == FICHA || que >= 100;
			enLaRueda(que == 250 ? "rueda_mayor" : grande ? "rueda_grande" : que >= PRECIO_RUEDA ? "rueda_gana" : "recupera", grande ? 1 : 0.85F, 1,
				grande ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : que >= PRECIO_RUEDA ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.EXPERIENCE_ORB_PICKUP);
			if (que == 250) {
				nivel.sendParticles(ParticleTypes.FIREWORK, arriba.x, arriba.y, arriba.z, 90, 0.4, 0.3, 0.4, 0.2);
			}
		}
		if (n >= SalaSuerte.GIRO + ENSENA_RUEDA) {
			enRueda = null;
			if (t.repite) {
				empezar(t.quien, 0);
			}
		}
	}

	private static void dar(Tirada t, String motivo) {
		if (!t.dado) {
			t.dado = true;
			dar(t.quien, motivo, t.monedas, t.fichas);
		}
	}

	// --- Sonido y luz ------------------------------------------------------------------------------------------------------

	static void sonar(Vec3 p, SoundEvent s, float volumen, float tono) {
		CalvosCraft.servidor().overworld().playSound(null, p.x, p.y, p.z, s, SoundSource.BLOCKS, volumen, tono);
	}

	/** La rueda la oyen igual quien la gira y quienes la rodean. */
	private static void enLaRueda(String cual, float volumen, float tono, SoundEvent siNo) {
		SonidoSuerte.sonar(SalaSuerte.rueda().frente(0, 4, 1), null, cual, volumen, tono, siNo, OYEN_RUEDA, 1);
	}

	/** Las que suenan en tono menor, más oscuras. */
	private static final Set<String> MENORES = Set.of("objetos", "creeper", "nether");

	/** Lo que hay que acelerar un sonido para que suba esos semitonos. */
	private static float grado(int semitonos) {
		return (float) Math.pow(2, semitonos / 12.0);
	}

	private static void monedas(ServerLevel nivel, Vec3 p, int cuantas) {
		nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.GOLD_NUGGET), p.x, p.y, p.z, cuantas, 0.3, 0.25, 0.3, 0.16);
	}

	static void cartel(ServerLevel nivel, String texto, float tamano, Vec3 p, float rumbo) {
		cartel(nivel, texto, tamano, p, rumbo, LETRERO);
	}

	static void cartel(ServerLevel nivel, String texto, float tamano, Vec3 p, float rumbo, int dura) {
		CARTELES.add(new Cartel(Globo.aviso(nivel, texto, tamano).fijo(rumbo).poner(nivel, p.x, p.y, p.z), nivel.getServer().getTickCount() + dura, dura, 0));
	}

	/** Lo que se acaba de pagar, en rojo, o de ganar, en verde y mayor: un globo con la cantidad y una moneda, que sube y desaparece. */
	static void cuenta(int monedas, float tamano, Vec3 p, float rumbo) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		int dura = monedas < 0 ? PAGO : LETRERO;
		CARTELES.add(new Cartel(Globo.aviso(nivel, (monedas < 0 ? "&c&l-" : "&a&l+") + Texto.numero(Math.abs(monedas)) + "¤", tamano).fijo(rumbo).poner(nivel, p.x, p.y, p.z), nivel.getServer().getTickCount() + dura, dura, monedas < 0 ? 0.5 : 0.3));
	}

	// --- Cada tic ------------------------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer servidor) {
		TIRADAS.entrySet().removeIf(e -> {
			tick(e.getKey(), e.getValue());
			return e.getValue().t > SalaSuerte.PARA[2] + ENSENA;
		});
		SalaSuerte.tick();
		Casino.tick(servidor);
		if (enRueda != null) {
			tickRueda();
		}
		int ahora = servidor.getTickCount();
		CARTELES.removeIf(c -> {
			if (ahora >= c.hasta) {
				c.globo.quitar();
			} else if (c.sube > 0 && (c.hasta - ahora) % 2 == 0) {
				// Cada vez más despacio.
				c.globo.subir(c.sube * 4 * (c.hasta - ahora) / (c.dura * c.dura), 3);
			}
			return ahora >= c.hasta;
		});
		if (ahora % 5 == 0 && SalaSuerte.bote() != null) {
			SalaSuerte.bote().poner((int) Parcelas.bote());
		}
	}

	/** Al irse el jugador o apagarse el servidor: las monedas se entregan ya; los objetos, cuando vuelva. */
	public static void cerrar(UUID quien) {
		TOCADA.remove(quien);
		Caja.cerrar(quien);
		Casino.salir(quien);
		for (Tirada t : TIRADAS.values()) {
			if (quien == null || t.quien.equals(quien)) {
				dar(t, "Premios de las tragaperras");
			}
		}
		if (enRueda != null && (quien == null || enRueda.quien.equals(quien))) {
			dar(enRueda, "Premios de la rueda");
			if (enRueda.repite) {
				enRueda.repite = false;
				dar(enRueda.quien, "Premios de la rueda", PRECIO_RUEDA, 0);
			}
		}
	}

	// --- Las ventanas ------------------------------------------------------------------------------------------------------------

	private static List<MutableComponent> fila(String... celdas) {
		return Arrays.stream(celdas).map(Texto::de).toList();
	}

	/** Tantos dibujos de ese símbolo como hacen falta y lo que dan. */
	private static MutableComponent premio(SalaSuerte.Maquina m, int i, int veces, Premio p, String texto) {
		return Marca.poner(Texto.de(texto), "celda;dibujo=suerte/" + m.tema + "_" + i + "_3d;veces=" + veces + (p == null ? "" : ";premio=item/" + BuiltInRegistries.ITEM.getKey(p.item).getPath()));
	}

	private static MutableComponent premio(SalaSuerte.Maquina m, int i, int veces, Premio p, int monedas) {
		return premio(m, i, veces, p, p != null ? "&e" + p.texto() : "&e¤" + Texto.numero(monedas));
	}

	/** El botón de jugar; en gris y con lo que le falta, si no le llegan las monedas. */
	static ActionButton jugar(ServerPlayer j, int precio, String texto, String ayuda, String orden) {
		String faltan = faltan(j, precio);
		return faltan == null ? Ventanas.principal(boton("gold_nugget", "&e&l" + texto, ayuda, 244, orden(orden))) : boton("barrier", "&7" + faltan, "&7Consíguelas con Ivy o en el Mercado", 244, null);
	}

	private static String delBote(int apuesta) {
		return apuesta >= ENTERO ? "El bote" : apuesta == 25 ? "Medio bote" : "Un quinto del bote";
	}

	private static void ventana(ServerPlayer j, SalaSuerte.Maquina m) {
		Parcelas.cambiar(j.getUUID(), c -> c.suerteVista = true);
		int tiradas = Parcelas.cuenta(j.getUUID()).suerteTiradas;
		List<String> simbolos = TEMAS.get(m.tema).simbolos;
		Premio[][] objetos = OBJETOS.get(m.tema);
		String bote = Texto.numero(parte(m.apuesta)), saldo = Texto.numero(Parcelas.cuenta(j.getUUID()).monedas);
		List<List<MutableComponent>> filas = new ArrayList<>();
		filas.add(List.of(Texto.de("&fCoronas"), Marca.poner(premio(m, 0, 3, null, "&e¤" + bote + (m.apuesta >= ENTERO ? ", el bote" : " del bote")), "corto=¤" + bote + ";cartel=" + delBote(m.apuesta).toUpperCase(Locale.ROOT)), premio(m, 0, 2, null, DOS[0] * m.apuesta)));
		for (int i = 1; i < simbolos.size(); i++) {
			String nombre = simbolos.get(i);
			filas.add(List.of(
				Texto.de("&f" + nombre.substring(0, 1).toUpperCase(Locale.ROOT) + nombre.substring(1)), premio(m, i, 3, objetos == null ? null : objetos[0][i], TRES[i] * m.apuesta),
				DOS[i] == 0 ? premio(m, i, 2, null, "&7Sin premio") : premio(m, i, 2, objetos == null ? null : objetos[1][i], DOS[i] * m.apuesta)
			));
		}
		List<DialogBody> cuerpo = List.of(
			texto("&fConsigue dos o tres símbolos iguales en la línea central, en cualquier orden." + (Bedrock.es(j) ? " Primero aparece el premio por tres iguales y después, por dos." : "")),
			Ventanas.tabla("Símbolo:134,Tres iguales:276,Dos iguales", filas),
			Ventanas.cartel(m.tema, delBote(m.apuesta), parte(m.apuesta), 
				new Ventanas.Cifra("Tus monedas", saldo).con("monedas"),
				new Ventanas.Cifra("Tiradas gratis", String.valueOf(tiradas)).con("calvomatica").nota(tiradas > 0 ? "Se usan antes que tus monedas" : "Consíguelas en la Calvomática"))
		);
		String ayuda = "&7Para volver a jugar, haz clic en la máquina";
		List<ActionButton> botones = List.of(tiradas > 0
			? Ventanas.principal(boton("calvoscraft:premio_tragaperras", "&a&lJugar gratis", ayuda, 244, orden("/casino jugar")))
			: jugar(j, m.apuesta, "Jugar por ¤" + m.apuesta, ayuda, "/casino jugar"));
		Ventanas.abrir(j, Marca.poner(Texto.de("&6&lTragaperras · " + NOMBRES.get(m.tema)), "v=1;maquina=" + m.tema), true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", "&7Para volver a ver los premios, haz clic en la placa de la máquina", 120, null), 1);
	}

	private static void ventanaRueda(ServerPlayer j) {
		boolean gratis = gratis(j.getUUID());
		List<DialogBody> cuerpo = List.of(
			texto("&fPuedes ganar hasta &e¤250&f, &d" + TIRADAS_FICHA + " tiradas gratis &fen la Calvomática u otro giro. También hay dos casillas sin premio."),
			texto(gratis ? "&fTu primera tirada de hoy es &agratis&f. ¿Quieres girar la rueda?" : "&fGirar la rueda cuesta &e¤" + PRECIO_RUEDA + "&f. ¿Quieres hacerlo?"), Ventanas.saldo(j, "Tiradas gratis", 0, null)
		);
		List<ActionButton> botones = List.of(gratis
			? Ventanas.principal(boton("gold_nugget", "&a&lGirar gratis", "&7Las demás de hoy costarán ¤" + PRECIO_RUEDA, 244, orden("/casino girar")))
			: jugar(j, PRECIO_RUEDA, "Girar por ¤" + PRECIO_RUEDA, "&7Mañana tendrás otra tirada gratis", "/casino girar"));
		Ventanas.abrir(j, "&6&lRueda de la suerte", true, DialogAction.CLOSE, cuerpo, List.of(), botones, Ventanas.abajo(boton("Cancelar", null, 120, null)), 1);
	}

	private static void ventanaBote(ServerPlayer j) {
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (int a : new int[] {50, 25, 10}) {
			filas.add(fila("&fMáquina de " + a, "&6" + delBote(a) + ": ¤" + Texto.numero(parte(a))));
		}
		Ventanas.abrir(
			j, "&6&lEl bote", true, DialogAction.CLOSE,
			List.of(texto("&fEl bote sube con cada tirada en las tragaperras. Se gana con &etres coronas &fen la línea central."), Ventanas.cartel("clasica", delBote(ENTERO), parte(ENTERO)), Ventanas.tabla("Tragaperras:220,Premio", filas)),
			List.of(), List.of(), boton("Cerrar", null, 120, null), 1
		);
	}
}
