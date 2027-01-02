package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

/**
 * Texto flotante con el fondo redondeado: los nombres, lo que dicen los personajes y los avisos de la plaza.
 * Son dos letreros, uno con el texto y otro justo detrás con el fondo, que es una letra de una fuente propia (herramientas/generar_globos.py).
 * Quien no tiene los gráficos del servidor ve, si hace falta, un letrero normal.
 */
public final class Globo {
	/** Lo que mide como mucho una línea, en píxeles de letra. */
	static final int ANCHO = 230;
	private static final int LINEAS = 6;
	private static final int MARGEN = 3;
	private static final int A_LOS_LADOS = 6;
	private static final int MINIMO = 16;
	private static final int PASO = 4;
	private static final int ANCHOS = 58;
	/** Los que hay con el doble de finura, para los nombres. */
	private static final int NOMBRES = 27;
	private static final int COLOR = 0x1E1A2C;
	private static final int OPACO = 0xDC;
	private static final float FONDO_DETRAS = -0.03F;
	private static final int SUAVE = 0xB8;
	/** En los avisos, el dibujo de la moneda, y lo que ocupa. */
	private static final char MONEDA = '¤';
	private static final int ANCHO_MONEDA = 15;
	private static final Component PALABRA = Component.literal("monedas").withColor(0xFFFFFF);
	private static final Component DIBUJO_MONEDA = Component.literal("\uE716").withStyle(Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("calvoscraft", "oro"))).withColor(0xFFFFFF));
	private static final Style FUENTE = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("calvoscraft", "globo"))).withColor(COLOR);

	/** En vez de un rumbo: se vuelve hacia quien mira. Junto a una máquina no, porque de lado se metería en ella. */
	public static final float GIRA = Float.NaN;

	/** Desde dónde se ven los nombres y, algo más lejos, las señales de las misiones, en bloques. */
	static final int NOMBRE_SE_VE = 16;
	private static final int SENAL_SE_VE = 32;
	private static final int FRASE_SE_VE = 26;

	private final List<Adorno.Letrero> letreros = new ArrayList<>();
	/** El de Bedrock, si está dibujado en su paquete: allí un letrero normal sale con el fondo negro, con otra letra y a través de las paredes. */
	private FigurasBedrock.Ancla dibujado;
	private float sube;
	/** Lo que ocupa de alto a tamaño 1, y a cuál está. */
	private final double entero;
	private float talla;

	private Globo(ServerLevel nivel, List<String> lineas, Component texto, Component deBedrock, float tamano, float sube, boolean nombre, Predicate<ServerPlayer> ve, boolean sencillo) {
		this.entero = (lineas.size() * 10 + 2 * MARGEN) * 0.025;
		this.talla = tamano;
		int ancho = lineas.stream().mapToInt(Globo::medir).max().orElse(0) + 2 * A_LOS_LADOS;
		int cual = Math.clamp((ancho - MINIMO + PASO - 1) / PASO, 0, ANCHOS - 1);
		int fila = nombre && cual < NOMBRES ? 0 : Math.min(lineas.size(), LINEAS);
		Component fondo = Component.literal(Character.toString(0xE000 + fila * 64 + cual)).setStyle(FUENTE);
		Predicate<ServerPlayer> bien = j -> ve.test(j) && Adorno.conGraficos(j);
		// El fondo, un pelo más lejos de quien mira, para que nunca tape las letras.
		Adorno.Letrero detras = this.letrero(nivel, fondo, 0, bien, tamano, sube, FONDO_DETRAS);
		detras.setTextOpacity((byte) (nombre ? SUAVE : OPACO));
		this.letrero(nivel, conMonedas(texto, DIBUJO_MONEDA), 0, bien, tamano, sube, 0);
		if (sencillo) {
			this.letrero(nivel, conMonedas(texto, PALABRA), OPACO << 24 | COLOR, j -> ve.test(j) && Adorno.sencillo(j), tamano, sube, 0);
			int dibujo = FigurasBedrock.globo(deBedrock.getString(), tamano);
			if (dibujo > 0) {
				this.dibujado = new FigurasBedrock.Ancla(nivel, "rotulo", ve).con("cual", dibujo);
				this.sube = sube;
			} else {
				this.letrero(nivel, conMonedas(deBedrock, PALABRA), OPACO << 24 | COLOR, j -> ve.test(j) && Adorno.esBedrock(j), tamano, sube, 0);
			}
		}
	}

	private Adorno.Letrero letrero(ServerLevel nivel, Component texto, int fondo, Predicate<ServerPlayer> ve, float tamano, float sube, float cerca) {
		Adorno.Letrero l = new Adorno.Letrero(nivel, texto, 1000, fondo, ve);
		l.setTransformation(new Transformation(new Vector3f(0, sube, cerca), null, new Vector3f(tamano), null));
		this.letreros.add(l);
		return l;
	}

	/** Cambia el signo de la moneda por su dibujo o, para quien no lo tiene, por la palabra. */
	private static Component conMonedas(Component texto, Component moneda) {
		if (texto.getString().indexOf(MONEDA) < 0) {
			return texto;
		}
		MutableComponent todo = Component.empty();
		for (Component c : texto.toFlatList()) {
			String[] tramos = c.getString().split(String.valueOf(MONEDA), -1);
			for (int i = 0; i < tramos.length; i++) {
				todo.append(Component.literal(tramos[i]).setStyle(c.getStyle()));
				if (i < tramos.length - 1) {
					todo.append(moneda.copy());
				}
			}
		}
		return todo;
	}

	/** Ese texto, con el signo de la moneda dibujado para quien tiene los gráficos del servidor y sin él para los demás. */
	static Component cifra(Component texto, boolean graficos) {
		return conMonedas(texto, graficos ? DIBUJO_MONEDA : Component.empty());
	}

	private static Component blanco(List<String> lineas) {
		return Component.literal(String.join("\n", lineas)).withColor(0xFFFFFF);
	}

	/** Lo que alguien dice, repartido en líneas. @param pie las últimas, con sus colores */
	static Globo frase(ServerLevel nivel, String frase, List<Component> pie, Predicate<ServerPlayer> ve) {
		boolean sencillo = nivel.players().stream().anyMatch(j -> ve.test(j) && !Adorno.conGraficos(j));
		List<String> lineas = partir(frase);
		MutableComponent texto = Component.empty().append(blanco(lineas));
		for (Component l : pie) {
			texto.append("\n").append(l);
			// De una tecla, aquí solo se sabe cómo se llama por dentro.
			lineas.add(l.getString().replaceAll("key\\.[a-z.]+", "C"));
		}
		Globo g = new Globo(nivel, lineas, texto, texto, 1, 0, false, ve, sencillo);
		return g.hasta(FRASE_SE_VE).despejado();
	}

	/** @param sencillo si también lo ve quien no tiene los gráficos del servidor */
	static Globo nombre(ServerLevel nivel, String nombre, int color, float sube, boolean sencillo) {
		return new Globo(nivel, List.of(nombre), Component.literal(nombre).withColor(color), Component.literal(nombre).withColor(color), 1, sube, true, j -> true, sencillo).hasta(NOMBRE_SE_VE);
	}

	/** Un aviso que ve todo el mundo, con los colores de {@link Texto} y las líneas ya partidas. «¤» es el dibujo de una moneda. */
	public static Globo aviso(ServerLevel nivel, String texto, float tamano) {
		return aviso(nivel, texto, tamano, j -> true);
	}

	public static Globo aviso(ServerLevel nivel, String texto, float tamano, Predicate<ServerPlayer> ve) {
		return new Globo(nivel, List.of(texto.split("\n")), Texto.de(texto), Texto.de(Bedrock.tactil(texto)), tamano, 0, false, ve, true);
	}

	/** Un signo encima del nombre de alguien, que ven solo algunos. @param sube lo que se separa de quien lo lleva */
	static Globo senal(ServerLevel nivel, String signo, float tamano, Predicate<ServerPlayer> ve, float sube) {
		return new Globo(nivel, List.of(signo), Texto.de(signo), Texto.de(signo), tamano, sube, true, ve, true).hasta(SENAL_SE_VE);
	}

	/** Más lejos de esos bloques no se dibuja. El juego lo mide en tramos de 64, con la distancia de entidades al 100 %. */
	Globo hasta(int bloques) {
		this.letreros.forEach(l -> l.setViewRange(bloques / 64F));
		return this;
	}

	/** Se dibuja por encima de los bloques: no lo tapan ni un mostrador ni un toldo. */
	Globo despejado() {
		this.letreros.forEach(l -> l.setFlags(Display.TextDisplay.FLAG_SEE_THROUGH));
		return this;
	}

	List<Adorno.Letrero> piezas() {
		return this.letreros;
	}

	/** El de Bedrock, o null si es uno más de los letreros. */
	FigurasBedrock.Ancla dibujado() {
		return this.dibujado;
	}

	/** Quieto y mirando hacia ese rumbo, en vez de girarse hacia quien mira. @param rumbo {@link #GIRA}, para que siga girándose */
	public Globo fijo(float rumbo) {
		if (Float.isNaN(rumbo)) {
			return this;
		}
		this.letreros.forEach(l -> {
			l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
			l.setYRot(rumbo);
		});
		if (this.dibujado != null) {
			this.dibujado.con("giro", enBedrock(rumbo));
		}
		return this;
	}

	/** En su paquete, un giro de 0 es que se vuelva hacia quien mira: el sur es 360. */
	static float enBedrock(float rumbo) {
		return Float.isNaN(rumbo) ? 0 : rumbo == 0 ? 360 : rumbo;
	}

	public Globo poner(ServerLevel nivel, double x, double y, double z) {
		this.mover(x, y, z);
		this.letreros.forEach(l -> Vida.pasajera(nivel, l));
		if (this.dibujado != null) {
			Vida.pasajera(nivel, this.dibujado);
		}
		return this;
	}

	/** Lo lleva encima alguien que anda: así se mueve con él sin mandar nada más. */
	Globo encima(ServerLevel nivel, Entity quien) {
		this.poner(nivel, quien.getX(), quien.getY(), quien.getZ());
		this.letreros.forEach(l -> l.startRiding(quien, true, false));
		return this;
	}

	void mover(double x, double y, double z) {
		this.letreros.forEach(l -> l.setPos(x, y, z));
		this.moverDibujado(x, y, z);
	}

	/** El de Bedrock no puede ir montado: si lo lleva alguien que anda, hay que moverlo con él. */
	void moverDibujado(double x, double y, double z) {
		if (this.dibujado != null && (this.dibujado.getX() != x || this.dibujado.getY() != y + this.sube || this.dibujado.getZ() != z)) {
			this.dibujado.mover(x, y + this.sube, z);
		}
	}

	/** Sube un poco, sin saltos si se llama cada pocos tics. */
	public void subir(double cuanto, int tics) {
		this.suavizar(tics);
		Entity e = this.letreros.getFirst();
		this.mover(e.getX(), e.getY() + cuanto, e.getZ());
	}

	/** Lo que ocupa de alto, en bloques. */
	double alto() {
		return this.entero * this.talla;
	}

	/** Cambia de tamaño sin separarse de su borde de abajo. El de Bedrock, no: está dibujado. */
	void talla(float talla) {
		if (talla != this.talla) {
			this.talla = talla;
			for (int i = 0; i < this.letreros.size(); i++) {
				this.letreros.get(i).setTransformation(new Transformation(new Vector3f(0, this.sube, i == 0 ? FONDO_DETRAS : 0), null, new Vector3f(talla), null));
			}
		}
	}

	void suavizar(int tics) {
		this.letreros.forEach(l -> {
			l.setPosRotInterpolationDuration(tics);
			l.setTransformationInterpolationDuration(tics);
			l.setTransformationInterpolationDelay(0);
		});
	}

	double y() {
		return this.letreros.getFirst().getY();
	}

	public void quitar() {
		this.letreros.forEach(Entity::discard);
		if (this.dibujado != null) {
			this.dibujado.discard();
		}
	}

	public boolean quitado() {
		return this.letreros.stream().anyMatch(Entity::isRemoved);
	}

	// --- Medidas ---------------------------------------------------------------------------------------

	/** Lo que mide un texto con la letra del juego. */
	public static int medir(String texto) {
		int ancho = 0;
		boolean negrita = false;
		for (int i = 0; i < texto.length(); i++) {
			char c = texto.charAt(i);
			if (c == '&' && i + 1 < texto.length()) {
				negrita = texto.charAt(++i) == 'l';
				continue;
			}
			if (c == MONEDA) {
				ancho += ANCHO_MONEDA;
				continue;
			}
			ancho += negrita ? 1 : 0;
			ancho += "!',.:;i|¡·".indexOf(c) >= 0 ? 2 : "`lí‘’".indexOf(c) >= 0 ? 3 : " \"()*I[]t{}Í".indexOf(c) >= 0 ? 4 : "<>fkªº“”".indexOf(c) >= 0 ? 5 : "@~«»–€".indexOf(c) >= 0 ? 7 : c == '…' ? 8 : c == '—' ? 9 : 6;
		}
		return ancho;
	}

	private static List<String> partir(String frase) {
		int total = medir(frase);
		// Líneas parecidas entre sí, para que no quede una palabra suelta en la última.
		int tope = Math.min(ANCHO, Math.max(total / Math.max(1, (int) Math.ceil(total / (ANCHO * 0.92))) + 24, 60));
		List<String> lineas = new ArrayList<>();
		StringBuilder linea = new StringBuilder();
		for (String palabra : frase.split(" ")) {
			if (!linea.isEmpty() && medir(linea + " " + palabra) > tope) {
				lineas.add(linea.toString());
				linea.setLength(0);
			}
			linea.append(linea.isEmpty() ? "" : " ").append(palabra);
		}
		lineas.add(linea.toString());
		return lineas;
	}
}
