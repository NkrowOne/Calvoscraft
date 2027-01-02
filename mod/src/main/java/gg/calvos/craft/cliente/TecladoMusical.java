package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.cliente.Solista.Modo;
import gg.calvos.craft.juego.Conjunta;
import gg.calvos.craft.juego.Repertorio.Ficha;
import gg.calvos.craft.juego.Repertorio;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.juego.Timbre.Melodia;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Sintetizador;
import gg.calvos.craft.red.TecladoPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Las teclas de un piano o del teclado electrónico, para tocarlas con las del ordenador o con el ratón: varias notas a la vez, pedal y, si se quiere, acordes con una sola tecla.
 * El electrónico tiene además cuatro sonidos ({@link Sintetizador}) y una palanca que dobla las notas.
 * Lo que suena deja una estela de luz. También se puede seguir una pieza: sus notas caen sobre las teclas y esperan; la otra mano la toca el juego, al ritmo que lleve el jugador.
 */
final class TecladoMusical extends Screen {
	/** Las teclas del ordenador, desde el do grave: abajo, una octava; arriba, lo que sigue. Van por su sitio, no por el idioma del teclado. */
	private static final String TECLAS = "ZSXDCVGBHNJMQ2W3ER5T6Y7UI9O0P";
	/** La nota de la primera de ellas, y las que se ven dibujadas, de do a do. */
	private static final int PRIMERA = 48, BAJA = 36, ALTA = 84, OCTAVA = 12;
	private static final int ANCHO = 780, CAMPO = 190, BLANCA = 98, NEGRA = 62, PIE = 40, FILA = 23, BOTON = 28, AIRE = 18, FUERZA = 120;
	private static final String AVANZAR = "Avanzar tocando", CON_ACORDES = "Acordes";
	/** Las maneras de tocar una pieza, como en los demás instrumentos. */
	private static final List<String> MANERAS = List.of("elegir las notas", "avanzar tocando");
	/** Lo que se espera, en milésimas, antes de volver a enseñar el título y las opciones. */
	private static final int CALLADO = 2800;
	/** Las teclas, cuando solo se ven ellas. */
	private static final int BLANCA_BREVE = 66, NEGRA_BREVE = 38;
	/** Lo que sube la luz, en unidades por milésima, y lo que mide una nota corriente al caer. */
	private static final float SUBE = .052F, NOTA = 19;
	/** Un tic de una pieza, en milésimas, si el jugador no lleva otro ritmo, y entre cuáles puede llevarlo. */
	private static final float TIC = 50, RAPIDO = 24, LENTO = 115;
	/** Lo que caen en cada milésima las notas de una canción. */
	private static final float CAE = .082F;
	/** Los sonidos del electrónico; lo que hay que arrastrar el ratón para doblar del todo la nota; cada cuántas milésimas se cuenta a los demás, y a partir de cuánto silencio se les repite el sonido elegido. */
	private static final String[] SONIDOS = {"Piano eléctrico", "Solista", "Órgano", "Cuerdas"};
	private static final int TIRON = 64, CUENTA = 30, SE_OLVIDA = 1200;
	/** Lo que tardan en caer, una tras otra, las notas de un acorde, lo que el pedal se queda levantado al cambiarlo y lo que deja sonar el final de una pieza. */
	private static final int RASGUEO = 9, PEDALADA = 75, RESUENA = 2500;
	/** Cuánto antes de su hora se toca una nota que suena sola, en milésimas: lo que tarda en oírse. */
	private static final int SE_ADELANTA = 12;

	/** Lo que solo hace falta andando: quedaría debajo de las teclas. */
	private static final List<Identifier> SOBRA = List.of(VanillaHudElements.CROSSHAIR, VanillaHudElements.HOTBAR, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
		VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.EXPERIENCE_LEVEL);

	private record Acorde(String nombre, int... notas) {
	}

	/** Lo que toca cada tecla de abajo con los acordes puestos: en las blancas, los más corrientes en do mayor; en las negras, sus vecinos. */
	private static final Acorde[] ACORDES = {
		new Acorde("Do", 36, 48, 52, 55), new Acorde("Do7", 36, 48, 52, 58), new Acorde("Rem", 38, 50, 53, 57), new Acorde("Re", 38, 50, 54, 57), new Acorde("Mim", 40, 52, 55, 59),
		new Acorde("Fa", 41, 48, 53, 57), new Acorde("Fam", 41, 48, 53, 56), new Acorde("Sol", 43, 50, 55, 59), new Acorde("Sol7", 43, 50, 53, 59), new Acorde("Lam", 45, 52, 57, 60),
		new Acorde("La", 45, 52, 57, 61), new Acorde("Mi", 40, 52, 56, 59)};

	/** La luz que deja una nota: desde cuándo suena y hasta cuándo, o -1 si sigue. */
	private static final class Estela {
		final int n;
		final long desde;
		final float fuerza;
		long hasta = -1;

		Estela(int n, long desde, float fuerza) {
			this.n = n;
			this.desde = desde;
			this.fuerza = fuerza;
		}
	}

	/** Una nota que toca el juego: las de un acorde, que no caen todas a la vez, y las de la otra mano. @param dura en milésimas, o -1 si la suelta el jugador */
	private record Luego(long cuando, int n, float fuerza, int dura) {
	}

	/** Un nombre de los de debajo de las teclas. */
	private record Opcion(String t, boolean puesta, Runnable hace) {
		float mide(Pintor p) {
			return p.mide("gruesa_10", this.t) + AIRE;
		}
	}

	/** Un botón de la ventana. */
	private record Zona(float x, float y, float w, float h, Runnable hace) {
		boolean dentro(float px, float py) {
			return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
		}
	}

	private final Timbre timbre;
	/** Cuándo termina la prueba de la tienda, o cero. */
	private final long acaba;
	private final Apuntes apuntes = new Apuntes();
	/** Cuántos dedos hay en cada nota: puede haber más de uno, si coinciden las dos manos. */
	private final int[] dedos = new int[128];
	private final float[] brillo = new float[128];
	/** Las teclas del ordenador que están bajadas, con las notas que pusieron. */
	private final Map<Integer, int[]> bajadas = new HashMap<>();
	private final List<Estela> estelas = new ArrayList<>();
	private final List<Luego> luego = new ArrayList<>();
	/** Las notas que toca el juego y cuándo las suelta. */
	private final List<Luego> sueltas = new ArrayList<>();
	/** La tecla que pisa el ratón, y la nota que ha sonado con ella: al avanzar tocando no es la misma. */
	private int raton = -1, suRaton = -1;
	private boolean acordes, pedal, pisado, cerrado, regula;
	/** Si la prueba ya ha terminado: el teclado sigue a la vista, para que lo que se estaba pulsando no haga otra cosa en el juego. */
	private boolean terminada;
	private long pisa = Long.MAX_VALUE;
	private static float fuerza = .62F;
	/** El sonido elegido, que se recuerda de una vez para otra. */
	private static int sonido;
	/** Si en las piezas cualquier tecla es la nota siguiente. */
	private boolean avanza;
	/** La palanca, de -1 a 1: dónde está, hacia dónde va y lo último que se ha contado; a qué altura la ha agarrado el ratón, y cuándo se contó. */
	private float palanca, tira, contada, agarra = Float.NaN;
	private long cuenta, huella;
	/** Por dónde ha pasado la palanca, cada HUELLA milésimas: las estelas se tuercen igual. */
	private final float[] camino = new float[256];
	private static final int HUELLA = 20;
	/** Cuándo se ha movido la rueda del ratón por última vez, que cambia la fuerza. */
	private long rueda;
	/** Al verse de frente, la cámara se pone del lado abierto de la tapa, donde estaría el público: los grados que se aparta y su inclinación. */
	private static final float DEL_PUBLICO = 62, DESDE_ARRIBA = -18;
	private float unidad = 1;
	private final Luces motas = new Luces();
	/** Cuándo se dibujó por última vez, cuándo sonó la última nota, cuándo se eligió lo que se toca, cuándo se movió el ratón y cuándo se terminó la pieza. */
	private long antes, ultima, elegida = ahora(), movido = ahora(), fin;
	private float suX, suY, suelo;
	/** Lo que ha pasado desde la imagen anterior, en segundos. */
	private float paso;
	/** Lo que se ven el título y las opciones. */
	private final Rotulo rotulo = new Rotulo();
	private float opciones = 1;
	private float[][] sitios = new float[0][];
	private final List<Zona> zonas = new ArrayList<>();

	// La pieza que sigue, o null si toca libre.
	private Melodia pieza;
	/** Cuándo empieza cada nota, en tics, y lo que dura entera. */
	private int[] inicio = {};
	private int total;
	/** La nota que se espera, o -1 al acabar; desde qué tic se cuenta y cuándo fue. */
	private int van;
	private int suTic;
	private long suHora;
	private float ritmo = TIC, porTic = 1;
	/** Por dónde va lo que se dibuja de la pieza. */
	private Marcha marcha = new Marcha();
	/** Lo que ya ha tocado la otra mano. */
	private int otra;
	/** La canción que se toca con su base, o null; y si se ha parado a mitad. */
	private Lectura lectura;
	private boolean parada;
	/** Lo que se puede tocar con él de la manera elegida, y el título que hay que buscar ahí al cambiar de manera, o null. */
	private List<Modo> modos = List.of();
	private String busca;
	/** Cuánto tapa la lista de canciones lo demás, de 0 a 1. */
	private float tapa;
	/** Su lista de canciones: la misma que la de los instrumentos que se llevan en la mano. */
	private final Cancionero.Fuente lista = new Cancionero.Fuente() {
		@Override
		public Timbre timbre() {
			return TecladoMusical.this.timbre;
		}

		@Override
		public List<Modo> modos() {
			return TecladoMusical.this.modos;
		}

		@Override
		public int cual() {
			String t = TecladoMusical.this.busca != null ? TecladoMusical.this.busca : TecladoMusical.this.ficha().titulo();
			return IntStream.range(0, this.modos().size()).filter(i -> this.modos().get(i).ficha().titulo().equals(t)).findFirst().orElse(0);
		}

		@Override
		public void pone(int cual) {
			Modo m = this.modos().get(cual);
			if (m.tema() != null) {
				TecladoMusical.this.poner(m.tema());
			} else {
				TecladoMusical.this.poner(m.melodia());
			}
		}

		@Override
		public boolean alPasar() {
			return false;
		}

		@Override
		public boolean deja() {
			return TecladoMusical.abierto() == TecladoMusical.this && !enCancion();
		}

		@Override
		public List<String> maneras() {
			return TecladoMusical.this.timbre.melodias().isEmpty() ? List.of() : MANERAS;
		}

		@Override
		public String estaManera() {
			return MANERAS.get(TecladoMusical.this.avanza ? 1 : 0);
		}
	};

	/** La cámara de antes de sentarse, y hacia dónde miraba el jugador, mientras se ve de frente. */
	private final CameraType camara = Minecraft.getInstance().options.getCameraType();
	private float[] miraba;

	private TecladoMusical(Timbre timbre, String nombre, int queda) {
		super(Component.literal(nombre));
		this.timbre = timbre;
		this.acaba = queda > 0 ? ahora() + queda * 50L : 0;
		this.reunir();
		Orquesta.preparar(timbre, true);
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(TecladoPayload.TYPE, TecladoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(TecladoPayload.TYPE, (t, contexto) -> {
			Timbre timbre = Timbre.de(t.instrumento());
			if (timbre != null) {
				Minecraft.getInstance().gui.setScreen(new TecladoMusical(timbre, t.nombre(), t.queda()));
			}
		});
		// Durante una canción sobran también el chat y la barra de arriba.
		for (Identifier id : List.of(VanillaHudElements.CHAT, VanillaHudElements.BOSS_BAR)) {
			HudElementRegistry.replaceElement(id, antes -> (g, t) -> {
				if (!Mastil.enEscena() && !Partitura.enEscena() && !Vaiven.enEscena()) {
					antes.extractRenderState(g, t);
				}
			});
		}
		for (Identifier id : SOBRA) {
			HudElementRegistry.replaceElement(id, antes -> (g, t) -> {
				if (!(Minecraft.getInstance().gui.screen() instanceof TecladoMusical) && !Mastil.enEscena() && !Partitura.enEscena() && !Vaiven.enEscena() && !(id.equals(VanillaHudElements.CROSSHAIR) && (Partitura.seVe() || Cordaje.seVe() || Vaiven.seVe() || Cancionero.abierto()))) {
					antes.extractRenderState(g, t);
				}
			});
		}
	}

	/** Lo manda el servidor: se ha acabado la prueba, o ya no lo tiene. */
	static void cerrar() {
		if (Minecraft.getInstance().gui.screen() instanceof TecladoMusical t && !t.terminada) {
			if (t.acaba > 0) {
				t.poner((Melodia) null);
				t.cerrado = t.terminada = true;
				t.acordes = false;
				t.raton = -1;
				t.agarra = Float.NaN;
				t.tira = t.palanca = t.contada = 0;
				Orquesta.yo(t.timbre).gesto(Instrumento.CALLA, 0, 0, 0);
				t.apuntes.borrar();
			} else {
				t.cerrado = true;
				t.onClose();
			}
		}
	}

	private static long ahora() {
		return Solista.ahora();
	}

	// ---- Tocar ----

	private void gesto(byte que, int n, float f) {
		Orquesta.yo(this.timbre).gesto(que, n, f, 0);
		this.apuntes.apuntar(que, n, f, 0);
	}

	private void nota(int n, float f) {
		if (this.timbre.electronico() && ahora() - this.ultima > SE_OLVIDA && IntStream.of(this.dedos).allMatch(d -> d == 0)) {
			// Quien acaba de llegar no sabe cuál es.
			this.gesto(Instrumento.SONIDO, sonido, 0);
		}
		if (ahora() - this.ultima > Solista.SE_VE) {
			// Empieza a tocar: el nombre de la pieza se queda a la vista unos segundos más.
			this.elegida = ahora();
		}
		// Dos pulsaciones nunca salen iguales.
		f = Math.clamp(f + (float) (Math.random() - .5) * .05F, .08F, 1);
		this.gesto(Instrumento.NOTA, n, f);
		this.apagar(n);
		this.ultima = ahora();
		this.dedos[n]++;
		this.brillo[n] = 1;
		this.estelas.add(new Estela(n, ahora(), f));
	}

	private void levantar(int n) {
		if (n >= 0) {
			this.dejar(n);
		}
	}

	/** Se levanta el dedo. Una nota acertada de una canción suena hasta donde dura. */
	private void dejar(int n) {
		int falta = this.lectura == null ? 0 : this.lectura.sostiene(n);
		if (falta > 0) {
			this.sueltas.add(new Luego(ahora() + falta, n, 0, 0));
		} else {
			this.suelta(n);
		}
	}

	private void suelta(int n) {
		if (this.dedos[n] > 0 && --this.dedos[n] == 0) {
			this.gesto(Instrumento.SUELTA, n, 0);
			this.apagar(n);
		}
	}

	private void apagar(int n) {
		for (Estela e : this.estelas) {
			if (e.n == n && e.hasta < 0) {
				e.hasta = ahora();
			}
		}
	}

	private void pedal(boolean pisa) {
		if (pisa != this.pisado) {
			this.pisado = pisa;
			this.gesto(Instrumento.PEDAL, pisa ? 1 : 0, 0);
		}
	}

	/** La palanca sigue al ratón y, al soltarla, vuelve a su sitio. */
	private void doblar(float dt) {
		if (this.palanca != this.tira) {
			this.palanca += (this.tira - this.palanca) * (1 - (float) Math.exp(-dt / .03F));
			this.palanca = Math.abs(this.tira - this.palanca) < .004F ? this.tira : this.palanca;
			Orquesta.yo(this.timbre).gesto(Instrumento.PALANCA, 0, 0, this.palanca);
		}
		if (this.contada != this.palanca && ahora() - this.cuenta >= CUENTA) {
			this.contada = this.palanca;
			this.cuenta = ahora();
			this.apuntes.apuntar(Instrumento.PALANCA, 0, 0, this.palanca);
		}
		long h = ahora() / HUELLA;
		float era = this.camino[(int) (this.huella & 255)];
		for (long i = Math.max(this.huella + 1, h - 255); i <= h; i++) {
			this.camino[(int) (i & 255)] = era + (this.palanca - era) * (i - this.huella) / (h - this.huella);
		}
		this.huella = h;
	}

	/** Lo que doblaba la palanca en ese momento, de -1 a 1, sin las esquinas. */
	private float doblaba(double cuando) {
		double i = cuando / HUELLA;
		float suma = 0;
		for (int k = -2; k <= 2; k++) {
			suma += (3 - Math.abs(k)) * this.huella(i + k);
		}
		return suma / 9;
	}

	private float huella(double i) {
		i = Math.clamp(i, this.huella - 254, this.huella);
		long a = (long) i;
		float k = (float) (i - a);
		return this.camino[(int) (a & 255)] * (1 - k) + this.camino[(int) (Math.min(a + 1, this.huella) & 255)] * k;
	}

	private boolean doblada(long desde, long hasta) {
		for (long i = Math.max(desde / HUELLA, this.huella - 254); i <= Math.min(hasta / HUELLA, this.huella); i++) {
			if (Math.abs(this.camino[(int) (i & 255)]) > .01F) {
				return true;
			}
		}
		return false;
	}

	/** Una tecla del ordenador. @param i su lugar en TECLAS */
	private void bajar(int tecla, int i) {
		if (this.bajadas.containsKey(tecla)) {
			return;
		}
		if (this.conAcordes() && i < OCTAVA) {
			int[] notas = ACORDES[i].notas;
			for (int k = 0; k < notas.length; k++) {
				this.luego.add(new Luego(ahora() + k * RASGUEO, notas[k], fuerza - (k == 0 ? .05F : .13F), -1));
			}
			this.bajadas.put(tecla, notas);
			this.tocarLuego();
		} else {
			int suena = this.pulsar(PRIMERA + i, fuerza);
			this.bajadas.put(tecla, suena < 0 ? new int[0] : new int[] {suena});
		}
	}

	private void subir(int tecla) {
		int[] notas = this.bajadas.remove(tecla);
		if (notas != null) {
			for (int n : notas) {
				if (!this.luego.removeIf(l -> l.dura < 0 && l.n == n)) {
					this.dejar(n);
				}
			}
		}
	}

	/** @return la nota que suena hasta que se suelte la tecla, o -1 si no hay que soltar ninguna */
	private int pulsar(int n, float f) {
		int esperada = this.van >= 0 && this.pieza != null ? Timbre.DO + this.pieza.pasos()[2 * this.van] : -1;
		n = this.avanza && esperada >= 0 ? esperada : n;
		boolean espera = esperada == n;
		int cual = this.lectura == null ? Lectura.NINGUNA : this.lectura.pulsa(n);
		if (cual == Lectura.YA) {
			return -1;
		}
		boolean suya = espera || cual >= 0;
		this.nota(n, suya ? f + .07F : f);
		if (this.sitios.length > 0) {
			for (int k = suya ? 14 : 5; k > 0; k--) {
				this.motas.salta(this.medio(n), this.suelo - 3, suya ? 105 : 70, 0, color(n));
			}
		}
		if (espera) {
			this.avanzar();
		}
		return n;
	}

	/** Las notas de una canción que suenan solas detrás de la que se ha pulsado. */
	private void seguidas(float dt) {
		for (int i = this.lectura.suena(SE_ADELANTA + dt * 500); i >= 0; i = this.lectura.suena(SE_ADELANTA + dt * 500)) {
			int n = this.lectura.tecla(i);
			this.nota(n, fuerza);
			this.sueltas.add(new Luego(ahora() + this.lectura.tema.acaba(i) - this.lectura.tema.empieza(i), n, 0, 0));
		}
	}

	/** Si no sigue nada: ni una pieza ni una canción. */
	private boolean libre() {
		return this.pieza == null && this.lectura == null;
	}

	private boolean conAcordes() {
		return this.acordes && this.libre();
	}

	/** Lo que toca el juego, cada cosa a su hora. */
	private void tocarLuego() {
		long ahora = ahora();
		if (ahora >= this.pisa) {
			this.pisa = Long.MAX_VALUE;
			this.pedal(true);
		}
		for (Luego s : List.copyOf(this.sueltas)) {
			if (ahora >= s.cuando) {
				this.sueltas.remove(s);
				this.suelta(s.n);
			}
		}
		for (Luego l : List.copyOf(this.luego)) {
			if (ahora >= l.cuando) {
				this.luego.remove(l);
				if (l.n == Melodia.PEDAL || l.n == Melodia.SIN_PEDAL) {
					this.pedal(false);
					this.pisa = l.n == Melodia.PEDAL ? ahora + PEDALADA : Long.MAX_VALUE;
				} else {
					this.nota(l.n, l.fuerza);
					if (l.dura >= 0) {
						this.sueltas.add(new Luego(ahora + l.dura, l.n, 0, 0));
					}
				}
			}
		}
	}

	private void callar() {
		this.bajadas.clear();
		this.luego.clear();
		this.sueltas.clear();
		this.pisa = Long.MAX_VALUE;
		for (int n = 0; n < this.dedos.length; n++) {
			while (this.dedos[n] > 0) {
				this.suelta(n);
			}
		}
		this.pedal(this.pedal);
	}

	// ---- La pieza ----

	/** Una canción con su base, desde el principio. Si alguien ya la está tocando al lado, con él. */
	private void poner(Tema t) {
		if (Banda.mejorJuntos(t)) {
			return;
		}
		this.poner((Melodia) null);
		this.pedal(false);
		this.lectura = new Lectura(this.timbre, t, this.apuntes);
	}

	/** El que se está tocando, o null. */
	private static TecladoMusical abierto() {
		return Minecraft.getInstance().gui.screen() instanceof TecladoMusical t && !t.terminada ? t : null;
	}

	/** El piano o el teclado que se está tocando, o null. */
	static Timbre timbre() {
		TecladoMusical t = abierto();
		return t == null ? null : t.timbre;
	}

	static boolean enCancion() {
		TecladoMusical t = abierto();
		return t != null && t.lectura != null && !t.lectura.acabada();
	}

	/** Se une a quienes ya la están tocando, o pasa a otra parte. */
	static void entra(Tema cual) {
		TecladoMusical t = abierto();
		t.poner((Melodia) null);
		t.pedal(false);
		t.lectura = new Lectura(t.timbre, cual, t.apuntes);
	}

	/** Deja de tocar con los demás: se ha alejado demasiado. */
	static void fuera() {
		abierto().poner((Melodia) null);
	}

	private void sinCancion() {
		if (this.lectura != null) {
			this.lectura.deja();
			this.lectura = null;
		}
	}

	/** Lo que se puede tocar con él, en el orden de siempre ({@link Repertorio}). Una grabación no espera a nadie: avanzando, solo las piezas. */
	private void reunir() {
		List<Modo> l = new ArrayList<>();
		this.timbre.melodias().forEach(m -> l.add(Modo.de(m)));
		if (!this.avanza) {
			l.add(Modo.libre(null));
			Tema.de(this.timbre.clave()).stream().filter(t -> TemaAbierto.hay(t) && Solista.suya(this.timbre, t)).forEach(t -> l.add(Modo.de(t, false)));
		}
		l.sort(Comparator.comparing(Modo::ficha, Repertorio.ORDEN));
		this.modos = List.copyOf(l);
	}

	/** Con la lista abierta. Si la elegida también se toca así, sigue siendo la misma. */
	private void cambiarDeManera() {
		this.busca = Cancionero.elegida().ficha().titulo();
		this.avanza = !this.avanza;
		this.reunir();
		Cancionero.cambia();
		this.busca = null;
	}

	/** La lista de canciones, con la siguiente ya elegida; o, si alguien toca al lado algo que se puede tocar entre varios, se une a él. */
	private void canciones() {
		if (Banda.oferta() != null) {
			Banda.unirse();
		} else if (this.lista.deja()) {
			Cancionero.otra(this.lista);
		}
	}

	/** Como con los demás instrumentos: cierra la lista, para la canción o deja de tocar. */
	private void dejarlo() {
		if (Cancionero.abierto(this.lista)) {
			Cancionero.cierra();
		} else if (enCancion()) {
			this.callar();
			this.lectura.deja();
			this.parada = true;
			this.elegida = ahora();
			this.ultima = 0;
		} else {
			this.onClose();
		}
	}

	private boolean acabada() {
		return this.lectura != null ? this.lectura.acabada() : this.completa();
	}

	private void repetir() {
		if (this.lectura != null) {
			this.poner(this.lectura.tema);
		} else {
			this.poner(this.pieza);
		}
	}

	private void poner(Melodia m) {
		if (m == null && this.avanza) {
			this.avanza = false;
			this.reunir();
		}
		this.parada = false;
		this.callar();
		this.sinCancion();
		this.pieza = m;
		this.van = -1;
		this.elegida = ahora();
		this.ultima = this.fin = 0;
		if (m == null) {
			this.pedal(this.pedal);
			return;
		}
		int[] p = m.pasos();
		this.inicio = new int[p.length / 2];
		int t = 0;
		for (int i = 0; i < this.inicio.length; i++) {
			this.inicio[i] = t;
			t += p[2 * i + 1];
		}
		this.total = t;
		this.marcha = new Marcha();
		int[] duran = IntStream.range(0, this.inicio.length).filter(i -> p[2 * i] != Timbre.SILENCIO).map(i -> p[2 * i + 1]).sorted().toArray();
		this.porTic = NOTA / duran[duran.length / 2];
		this.ritmo = TIC;
		this.suTic = this.otra = 0;
		this.suHora = ahora() + 250;
		this.van = this.siguiente(-1);
		this.acompanar();
	}

	/** La siguiente que no es un silencio, o -1. */
	private int siguiente(int i) {
		int[] p = this.pieza.pasos();
		do {
			i++;
		} while (2 * i < p.length && p[2 * i] == Timbre.SILENCIO);
		return 2 * i < p.length ? i : -1;
	}

	private void avanzar() {
		long ahora = ahora();
		int tic = this.inicio[this.van];
		if (tic > this.suTic) {
			float r = (ahora - this.suHora) / (float) (tic - this.suTic);
			if (r > RAPIDO && r < LENTO) {
				this.ritmo += (r - this.ritmo) * .4F;
			}
		}
		// Si el jugador se adelanta, la otra mano le alcanza.
		this.luego.replaceAll(l -> l.dura >= 0 || l.n < 0 ? new Luego(Math.min(l.cuando, ahora), l.n, l.fuerza, l.dura) : l);
		this.suTic = tic;
		this.suHora = ahora;
		this.van = this.siguiente(this.van);
		this.acompanar();
		if (this.van < 0) {
			this.luego.add(new Luego(ahora + Math.round((this.total - tic) * this.ritmo) + RESUENA, Melodia.SIN_PEDAL, 0, 0));
		}
		this.tocarLuego();
	}

	/** Prepara lo que la otra mano toca hasta la siguiente nota del jugador. */
	private void acompanar() {
		int hasta = this.van < 0 ? Integer.MAX_VALUE : this.inicio[this.van];
		int[] o = this.pieza.otra();
		for (; 3 * this.otra < o.length && o[3 * this.otra] < hasta; this.otra++) {
			int tic = o[3 * this.otra], n = o[3 * this.otra + 1], dura = o[3 * this.otra + 2];
			boolean esPedal = n == Melodia.PEDAL || n == Melodia.SIN_PEDAL;
			boolean primera = this.otra == 0 || o[3 * this.otra - 2] == Melodia.PEDAL;
			this.luego.add(new Luego(this.suHora + Math.round((tic - this.suTic) * this.ritmo), esPedal ? n : Timbre.DO + n, fuerza - (primera ? .1F : .19F), Math.round(dura * this.ritmo)));
		}
	}

	/** Por qué tic va: corre con el ritmo del jugador y espera en cada nota. */
	private float tic() {
		float t = this.suTic + Math.max(0, ahora() - this.suHora) / this.ritmo;
		return Math.min(t, this.van < 0 ? this.total + 40 : this.inicio[this.van]);
	}

	private boolean completa() {
		return this.pieza != null && this.van < 0;
	}

	// ---- El teclado y el ratón ----

	/** Lo que hay escrito en esa tecla. */
	private static char letra(int tecla) {
		if (tecla == InputConstants.KEY_0) {
			return '0';
		}
		if (tecla >= InputConstants.KEY_1 && tecla < InputConstants.KEY_0) {
			return (char) ('1' + tecla - InputConstants.KEY_1);
		}
		return tecla >= InputConstants.KEY_A && tecla <= InputConstants.KEY_Z ? (char) ('A' + tecla - InputConstants.KEY_A) : ' ';
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		boolean abierta = Cancionero.abierto(this.lista);
		if (e.key() == InputConstants.KEY_ESCAPE) {
			if (abierta) {
				Cancionero.cierra();
			} else {
				this.onClose();
			}
			return true;
		}
		if (this.terminada) {
			return true;
		}
		if (this.minecraft.options.keyShift.matches(e)) {
			this.dejarlo();
			return true;
		}
		if (abierta) {
			if (this.minecraft.options.keyDrop.matches(e) && !this.lista.maneras().isEmpty()) {
				this.cambiarDeManera();
				return true;
			}
			if (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_DOWN) {
				Cancionero.gira(e.key() == InputConstants.KEY_UP ? 1 : -1);
				return true;
			}
			if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_SPACE) {
				Cancionero.toca();
				return true;
			}
		}
		if (this.teclaDeCanciones() && this.minecraft.options.keySwapOffhand.matches(e)) {
			this.canciones();
			return true;
		}
		if (this.minecraft.options.keyTogglePerspective.matches(e)) {
			this.camara();
			return true;
		}
		if (e.key() == InputConstants.KEY_SPACE) {
			this.pisar(true);
			return true;
		}
		if (this.timbre.electronico() && (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_DOWN)) {
			this.tira = e.key() == InputConstants.KEY_UP ? 1 : -1;
			return true;
		}
		int i = TECLAS.indexOf(letra(e.key()));
		if (i >= 0) {
			Cancionero.cierra();
			this.bajar(e.key(), i);
		}
		return true;
	}

	/** La tecla de las canciones, si no es una de las del piano: la de serie, la F, no lo es. */
	private boolean teclaDeCanciones() {
		String t = Salida.nombre(this.minecraft.options.keySwapOffhand);
		return t.length() != 1 || TECLAS.indexOf(t.toUpperCase(Locale.ROOT)) < 0;
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (this.terminada) {
			return true;
		}
		if (e.key() == InputConstants.KEY_SPACE) {
			this.pisar(false);
		} else if (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_DOWN) {
			this.tira = 0;
		}
		this.subir(e.key());
		return true;
	}

	/** Desde sus ojos, desde atrás y de frente, para verse tocar. De frente, la vista se levanta: si no, la cámara quedaría dentro del piano. */
	private void camara() {
		LocalPlayer j = this.minecraft.player;
		CameraType c = this.minecraft.options.getCameraType().cycle();
		this.minecraft.options.setCameraType(c);
		if (c == CameraType.THIRD_PERSON_FRONT && !this.timbre.electronico()) {
			this.miraba = new float[] {j.getYRot(), j.getXRot()};
			mirar(j, j.getYRot() + DEL_PUBLICO, DESDE_ARRIBA);
		} else {
			this.deVuelta(j);
		}
	}

	/** Deja la vista donde estaba antes de verse de frente. */
	private void deVuelta(LocalPlayer j) {
		if (this.miraba != null && j != null) {
			mirar(j, this.miraba[0], this.miraba[1]);
		}
		this.miraba = null;
	}

	private static void mirar(LocalPlayer j, float giro, float inclina) {
		j.setYRot(giro);
		j.setXRot(inclina);
		j.setYHeadRot(giro);
		j.yRotO = j.yHeadRotO = giro;
		j.xRotO = inclina;
	}

	/** El pedal del jugador. En una pieza lo lleva el juego. */
	private void pisar(boolean si) {
		this.pedal = si;
		if (this.pieza == null) {
			this.pedal(si);
		}
	}

	private static boolean negra(int n) {
		return switch (Math.floorMod(n, OCTAVA)) {
			case 1, 3, 6, 8, 10 -> true;
			default -> false;
		};
	}

	/** La nota que hay en ese punto, o -1. Las negras están delante de las blancas. */
	private int tecla(float x, float y) {
		for (int vuelta = 0; vuelta < 2; vuelta++) {
			for (int n = BAJA; n < BAJA + this.sitios.length; n++) {
				float[] z = this.sitios[n - BAJA];
				if (negra(n) == (vuelta == 0) && x >= z[0] && x < z[0] + z[2] && y >= z[1] && y < z[1] + z[3]) {
					return n;
				}
			}
		}
		return -1;
	}

	/** Cerca del borde, la tecla pesa menos y suena más fuerte. */
	private float conEl(int n, float y) {
		float[] z = this.sitios[n - BAJA];
		return Math.clamp(fuerza + ((y - z[1]) / z[3] - .6F) * .4F, .15F, 1);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		boolean abierta = Cancionero.abierto(this.lista);
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			if (e.button() != InputConstants.MOUSE_BUTTON_RIGHT || this.terminada) {
				return true;
			}
			if (abierta) {
				Cancionero.toca();
			} else if (this.acabada()) {
				this.repetir();
			} else if (this.timbre.electronico()) {
				this.agarra = y;
			}
			return true;
		}
		if (abierta && Cancionero.toca(x, y)) {
			return true;
		}
		int n = this.terminada ? -1 : this.tecla(x, y);
		if (n >= 0) {
			Cancionero.cierra();
			this.raton = n;
			this.suRaton = this.pulsar(n, this.conEl(n, y));
			return true;
		}
		for (Zona z : List.copyOf(this.zonas)) {
			if (z.dentro(x, y)) {
				z.hace.run();
				break;
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		if (!Float.isNaN(this.agarra)) {
			this.tira = Math.clamp((this.agarra - y) / TIRON, -1, 1);
		} else if (this.regula) {
			this.regular(x);
		} else if (this.raton >= 0) {
			int n = this.tecla(x, y);
			if (n >= 0 && n != this.raton) {
				int antes = this.suRaton;
				this.raton = n;
				this.suRaton = this.pulsar(n, this.conEl(n, y) - .06F);
				this.levantar(antes);
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			this.agarra = Float.NaN;
			this.tira = 0;
			return true;
		}
		this.regula = false;
		if (this.raton >= 0) {
			this.levantar(this.suRaton);
			this.raton = this.suRaton = -1;
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (Cancionero.abierto(this.lista)) {
			return Cancionero.gira(dy);
		}
		fuerza = Math.clamp(fuerza + (float) Math.signum(dy) * .06F, .2F, 1);
		this.rueda = ahora();
		return true;
	}

	private float barra, largo = 1;

	private void regular(float x) {
		fuerza = Math.clamp(.2F + .8F * (x - this.barra) / this.largo, .2F, 1);
	}

	private void clic(Runnable hace) {
		AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
		hace.run();
	}

	@Override
	public void tick() {
		Cancionero.mira();
		if (!this.terminada) {
			NotasGrabadas.de(this.timbre.clave()).enUso();
			this.apuntes.enviar(this.timbre.clave());
		}
	}

	@Override
	public void removed() {
		if (Cancionero.abierto(this.lista)) {
			Cancionero.cierra();
		}
		this.sinCancion();
		// Con él se levanta del piano: para las teclas, callar es irse.
		Orquesta.yo(this.timbre).gesto(Instrumento.CALLA, 0, 0, 0);
		if (!this.cerrado) {
			this.apuntes.apuntar(Instrumento.CALLA, 0, 0, 0);
			this.apuntes.enviar(this.timbre.clave());
		}
		this.cerrado = true;
		this.minecraft.options.setCameraType(this.camara);
		this.deVuelta(this.minecraft.player);
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ---- Dibujar ----

	/** Sin ventana: las teclas y las notas flotan sobre el juego, y se sigue viendo a quien escucha. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
	}

	private static int color(int n) {
		return Luces.color((n - BAJA) / (float) (ALTA - BAJA));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int ratonX, int ratonY, float a) {
		this.tocarLuego();
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		this.zonas.clear();
		long ahora = ahora();
		float rx = ratonX / this.unidad, ry = ratonY / this.unidad, dt = Math.clamp((ahora - this.antes) / 1000F, 0, .1F);
		this.antes = ahora;
		this.paso = dt;
		if (!this.terminada) {
			this.doblar(dt);
		}
		if (this.lectura != null) {
			this.lectura.avanza(dt);
			this.seguidas(dt);
		}
		if (Math.abs(rx - this.suX) + Math.abs(ry - this.suY) > .5F) {
			this.movido = ahora;
			this.suX = rx;
			this.suY = ry;
		}
		// Con la cámara fuera, solo las teclas, más bajas: lo demás taparía a quien toca.
		boolean breve = !this.terminada && !this.minecraft.options.getCameraType().isFirstPerson();
		float w = Math.min(ANCHO, p.ancho - 20), x = Math.round((p.ancho - w) / 2), medio = x + w / 2, blanca = breve ? BLANCA_BREVE : BLANCA;
		List<Opcion> suena = this.suena();
		// Si no caben en una fila, las teclas van debajo de cómo suena. Lo que ahora no se ofrece cuenta igual: así, al elegir otra cosa, nada cambia de sitio.
		boolean debajo = this.caben(p) > w;
		this.suelo = p.alto - blanca - (breve ? 14 : PIE + (debajo ? FILA : 0));
		float campo = Math.min(CAMPO, this.suelo - 30), sombra = breve ? 34 : campo + 10;
		this.colocar(x, this.suelo, w, blanca, breve ? NEGRA_BREVE : NEGRA);
		p.velo(x - 110, this.suelo - sombra, w + 220, sombra + p.alto - this.suelo + 70, Luces.opaco(Luces.VELO, breve ? .4F : .6F));
		if (this.terminada) {
			this.acabada(p, medio, this.suelo - campo / 2, rx, ry);
		} else if (breve) {
			this.estelas.removeIf(e -> e.hasta >= 0);
		} else {
			p.recortar(x - 12, this.suelo - campo, w + 24, campo - 4);
			p.alfa = 1 - this.tapa;
			if (this.libre()) {
				this.suben(p, campo);
			} else if (this.lectura != null) {
				this.corren(p, campo);
			} else {
				this.caen(p, campo);
			}
			p.alfa = 1;
			p.sinRecortar();
		}
		this.teclado(p, x, w, rx, ry);
		this.motas.dibuja(p, dt);
		if (this.lectura != null && !this.terminada) {
			Puntuacion.arder(this.lectura.anda(), dt);
			if (this.lectura.anda()) {
				Puntuacion.dibuja(p, Math.max(x - 14, 136), Math.min(x + w + 14, p.ancho - 96), this.suelo - (breve ? 60 : campo / 2), ahora, dt);
				Puntuacion.juicio(p, medio, this.suelo - (breve ? 22 : .3F * campo), true, ahora);
				Puntuacion.aviso(p, medio, this.suelo - (breve ? 90 : campo) - 6, ahora);
			}
		}
		if (this.acaba > 0 && !this.terminada) {
			String t = "Prueba: " + Math.max(0, Math.ceilDiv(this.acaba - ahora, 1000)) + " s";
			Luces.flota(p, "gruesa_15", t, x + w - p.mide("gruesa_15", t) - 2, this.suelo - 14, Luces.ORO, 1);
		}
		if (!this.terminada && !breve) {
			boolean fiesta = this.lectura != null ? this.lectura.acabada() && !this.parada : this.completa() && this.tic() > this.total;
			this.fin = !fiesta ? 0 : this.fin == 0 ? ahora : this.fin;
			fiesta &= ahora - this.fin < (this.lectura != null ? Repaso.SE_VE : Luces.FIESTA * 1000);
			if (fiesta && this.lectura != null) {
				float hace = ahora - this.fin;
				Repaso.dibuja(p, this.suelo - Repaso.ABAJO - 16, hace / 1000, Luces.suave((Repaso.SE_VE - hace) / 500));
			} else if (fiesta) {
				this.motas.fiesta(p, medio, this.suelo - campo / 2, (ahora - this.fin) / 1000F, dt, "Has tocado la pieza completa");
			}
			boolean callado = ahora - Math.max(this.ultima, this.fin) > CALLADO, presenta = ahora - this.elegida < Solista.PRESENTA;
			Ficha f = this.ficha();
			boolean elige = Cancionero.abierto(this.lista);
			String dice = fiesta || elige ? "" : ahora - this.elegida < Solista.FIRMA && !f.autor().isEmpty() ? f.autor() : callado ? this.ayuda() : "";
			this.rotulo.dibuja(p, f.titulo(), Repertorio.ritmo(this.lectura != null ? this.lectura.tema : this.pieza), !fiesta && !elige && (callado || presenta), dice, medio, this.suelo - campo + 52, dt);
			boolean hacenFalta = callado || ahora - this.movido < CALLADO;
			this.opciones += ((hacenFalta ? 1 : .16F) - this.opciones) * Math.min(1, dt * (hacenFalta ? 14 : 3));
			this.opciones(p, x, this.suelo + blanca + 9, w, suena, debajo, rx, ry);
		}
		this.tapa = this.terminada ? 0 : Cancionero.pinta(p, Math.max(110, Math.min(.4F * p.alto, this.suelo - 156)), this.suelo - 14, "Gira la rueda para elegir y haz clic derecho para tocar.");
		boolean mano = this.zonas.stream().anyMatch(z -> z.dentro(rx, ry)) || Cancionero.abierto(this.lista) && Cancionero.encima(rx, ry) >= 0;
		p.fin();
		if (mano || !this.terminada && this.tecla(rx, ry) >= 0) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	private Ficha ficha() {
		return this.lectura != null ? Repertorio.de(this.lectura.tema) : this.pieza != null ? Repertorio.de(this.pieza.nombre()) : Repertorio.libre(this.acordes ? "Con acordes" : "");
	}

	private String ayuda() {
		if (this.lectura != null) {
			return this.parada ? "Haz clic derecho para empezarla otra vez." : this.lectura.indicacion();
		}
		if (this.pieza != null) {
			return this.completa() ? "Haz clic derecho para repetirla." : this.avanza ? "Pulsa la tecla que quieras: cada vez suena la nota siguiente." : "Pulsa la tecla iluminada: la pieza te espera.";
		}
		if (this.timbre.electronico() && !this.acordes) {
			return "Toca con el teclado o con el ratón. Arrastra con el botón derecho para doblar la nota.";
		}
		return this.acordes ? "La fila de abajo toca acordes y la de arriba, la melodía. Prueba con Z, B, N y V."
			: "Toca con el teclado o con el ratón. El pedal es la barra espaciadora; la cámara, " + this.minecraft.options.keyTogglePerspective.getTranslatedKeyMessage().getString() + ".";
	}

	/** Dónde queda cada tecla. Las negras no van en el centro justo, como en un piano de verdad. */
	private void colocar(float x, float y, float w, float blanca, float negra) {
		int blancas = (int) IntStream.rangeClosed(BAJA, ALTA).filter(n -> !negra(n)).count();
		float ancho = w / blancas, angosta = ancho * .6F;
		this.sitios = new float[ALTA - BAJA + 1][];
		int b = 0;
		for (int n = BAJA; n <= ALTA; n++) {
			if (negra(n)) {
				float ladea = switch (n % OCTAVA) {
					case 1, 6 -> -.13F;
					case 3, 10 -> .13F;
					default -> 0;
				};
				this.sitios[n - BAJA] = new float[] {x + b * ancho - angosta / 2 + ladea * angosta, y, angosta, negra};
			} else {
				this.sitios[n - BAJA] = new float[] {x + b++ * ancho + .6F, y, ancho - 1.2F, blanca};
			}
		}
	}

	private float medio(int n) {
		float[] z = this.sitios[Math.clamp(n, BAJA, ALTA) - BAJA];
		return z[0] + z[2] / 2;
	}

	/** Lo que se ve de algo que está a esa altura: hacia arriba, las notas se deshacen. */
	private float cielo(float y, float campo) {
		return Luces.suave((y - this.suelo + campo) / 80);
	}

	/** Una nota de cristal, con su luz alrededor. @param ve cuánto se ve */
	private void cristal(Pintor p, int n, float arriba, float abajo, float ancho, float campo, float ve) {
		float x = this.medio(n), a = this.cielo(arriba, campo) * ve, b = this.cielo(abajo, campo) * ve;
		int c = color(n);
		p.luz(new float[] {x, x, x, x}, new float[] {arriba - 5, arriba + 3, abajo - 3, abajo + 5}, new float[] {ancho * 1.6F, ancho * 2.7F, ancho * 2.7F, ancho * 1.6F}, new int[] {Luces.opaco(c, 0), Luces.opaco(c, .45F * a), Luces.opaco(c, .45F * b), Luces.opaco(c, 0)}, 4);
		p.caja(x - ancho / 2, arriba, ancho, abajo - arriba, Math.min(7, ancho / 2), Luces.opaco(Luces.claro(c, .18F), .82F * a), Luces.opaco(c, .92F * b), false);
		p.borde(x - ancho / 2, arriba, ancho, abajo - arriba, Math.min(7, ancho / 2), 1, Luces.opaco(Luces.claro(c, .6F), .8F * Math.min(a, b)));
	}

	/** Al tocar libre, cada nota sube como una luz mientras se mantiene. */
	private void suben(Pintor p, float campo) {
		long ahora = ahora();
		this.estelas.removeIf(e -> e.hasta >= 0 && (ahora - e.hasta) * SUBE > campo + 8);
		for (Estela e : this.estelas) {
			float arriba = Math.max(this.suelo - campo - 8, this.suelo - (ahora - e.desde) * SUBE), abajo = e.hasta < 0 ? this.suelo + 6 : this.suelo - (ahora - e.hasta) * SUBE;
			if (this.timbre.electronico() && this.doblada(e.desde, e.hasta < 0 ? ahora : e.hasta)) {
				this.torcida(p, e.n, arriba, Math.max(abajo, arriba + 4), negra(e.n) ? 10 : 14, campo, e.hasta < 0 ? 1 : .75F, ahora);
			} else {
				this.cristal(p, e.n, arriba, Math.max(abajo, arriba + 4), negra(e.n) ? 10 : 14, campo, e.hasta < 0 ? 1 : .75F);
			}
		}
		for (Estela e : this.estelas) {
			if (e.hasta < 0) {
				int halo = Math.round(48 + 44 * e.fuerza);
				p.imagenDe("escena/brillo", this.medio(e.n) + this.corre(this.palanca) - halo / 2F, this.suelo - halo / 2F, halo, Luces.opaco(color(e.n), .85F));
			}
		}
	}

	/** Lo que se aparta una nota doblada, hacia la tecla que suena. */
	private float corre(float palanca) {
		return palanca * Sintetizador.DOBLA * (this.medio(ALTA) - this.medio(BAJA)) / (ALTA - BAJA);
	}

	/** La estela de una nota que se ha doblado: una cinta que va y viene como la palanca. */
	private void torcida(Pintor p, int n, float arriba, float abajo, float ancho, float campo, float ve, long ahora) {
		int puntos = Math.clamp(Math.round((abajo - arriba) / 1.6F), 6, 130);
		float[] x = new float[puntos], y = new float[puntos], halo = new float[puntos], borde = new float[puntos], dentro = new float[puntos];
		int[] luz = new int[puntos], filo = new int[puntos], color = new int[puntos];
		int c = color(n);
		for (int i = 0; i < puntos; i++) {
			y[i] = arriba + (abajo - arriba) * i / (puntos - 1);
			x[i] = this.medio(n) + this.corre(this.doblaba(ahora - Math.max(0, this.suelo - y[i]) / (double) SUBE));
			// Redonda en las puntas.
			float q = 1 - Math.min(1, Math.min(y[i] - arriba, abajo - y[i]) / (ancho / 2)), redonda = (float) Math.sqrt(1 - q * q), a = this.cielo(y[i], campo) * ve;
			halo[i] = ancho * (1.6F + 1.1F * redonda);
			borde[i] = ancho * redonda;
			dentro[i] = Math.max(0, borde[i] - 2);
			luz[i] = Luces.opaco(c, .45F * a * redonda);
			filo[i] = Luces.opaco(Luces.claro(c, .6F), .8F * a);
			color[i] = Luces.opaco(Luces.claro(c, .1F), .9F * a);
		}
		p.luz(x, y, halo, luz, puntos);
		p.cinta(x, y, borde, filo, puntos);
		p.cinta(x, y, dentro, color, puntos);
	}

	private void acabada(Pintor p, float medio, float y, float rx, float ry) {
		String ver = "Ver en la tienda", cerrar = "Cerrar";
		float a = p.mide("gruesa_10", ver) + 22, b = p.mide("gruesa_10", cerrar) + 22, x = medio - (a + 8 + b) / 2;
		p.velo(medio - 220, y - 70, 440, 140, Luces.opaco(Luces.VELO, .55F));
		Luces.centrado(p, "gruesa_26", "Prueba terminada", medio, y - 8, Luces.BLANCO, 1);
		this.boton(p, x, y + 10, ver, true, rx, ry, () -> {
			this.onClose();
			this.minecraft.getConnection().sendCommand("instrumentos ver " + this.timbre.clave());
		});
		this.boton(p, x + a + 8, y + 10, cerrar, false, rx, ry, this::onClose);
	}

	/** En una pieza, las notas caen hasta su tecla y ahí esperan. */
	private void caen(Pintor p, float campo) {
		float hace = Math.max(0, ahora() - this.suHora), techo = this.suelo - campo;
		float tic = this.marcha.sigue(this.suTic + hace / this.ritmo, this.van < 0 ? this.total + 40 : this.inicio[this.van], 1000 / this.ritmo, hace > 0, this.paso);
		int[] o = this.pieza.otra(), s = this.pieza.pasos();
		for (int i = 0; i < o.length; i += 3) {
			if (o[i + 1] == Melodia.PEDAL || o[i + 1] == Melodia.SIN_PEDAL) {
				continue;
			}
			int n = Timbre.DO + o[i + 1];
			float abajo = this.suelo - (o[i] - tic) * this.porTic, arriba = abajo - Math.max(4, o[i + 2] * this.porTic - 2);
			if (abajo > techo && arriba < this.suelo) {
				p.caja(this.medio(n) - 3.5F, arriba, 7, abajo - arriba, 3.5F, Luces.opaco(Luces.CLARO, .42F * this.cielo(arriba, campo)), Luces.opaco(Luces.CLARO, .55F * this.cielo(abajo, campo)), false);
			}
		}
		for (int i = 0; i < this.inicio.length; i++) {
			if (s[2 * i] == Timbre.SILENCIO) {
				continue;
			}
			int n = Timbre.DO + s[2 * i];
			float abajo = this.suelo - 4 - (this.inicio[i] - tic) * this.porTic, arriba = abajo - Math.max(10, s[2 * i + 1] * this.porTic - 3);
			if (abajo < techo || arriba > this.suelo) {
				continue;
			}
			float ancho = negra(n) ? 15 : 19;
			this.cristal(p, n, arriba, abajo, ancho, campo, 1);
			if (i == this.van) {
				float late = .5F + .5F * (float) Math.sin(ahora() / 210.0);
				p.borde(this.medio(n) - ancho / 2 - 1.5F, arriba - 1.5F, ancho + 3, abajo - arriba + 3, 8, 1.4F, Luces.opaco(Luces.BLANCO, (.3F + .6F * late) * this.cielo(arriba, campo)));
			}
			if (abajo <= this.suelo + .5F) {
				String t = this.queTecla(n);
				p.texto("gruesa_10", t, this.medio(n) - p.mide("gruesa_10", t) / 2F, abajo - (abajo - arriba < 14 ? 1.3F : 4), Luces.opaco(0xFF0A1024, this.cielo(abajo, campo)));
			}
		}
	}

	/** En una canción, caen a su ritmo y no esperan. Las acertadas brillan; las demás se apagan al pasar. */
	private void corren(Pintor p, float campo) {
		Tema t = this.lectura.tema;
		float techo = this.suelo - campo, pos = this.lectura.pos();
		for (int i = 0; i < t.cuantas(); i++) {
			float abajo = this.suelo - 4 - (t.empieza(i) - pos) * CAE, arriba = abajo - Math.max(12, (t.acaba(i) - t.empieza(i)) * CAE - 3);
			if (abajo < techo) {
				break;
			}
			if (arriba > this.suelo || !this.lectura.suya(i)) {
				continue;
			}
			int n = t.nota(i);
			// Las que suenan solas son más finas y no llevan letra: no hay que pulsarlas.
			boolean bien = this.lectura.bien(i), sola = this.lectura.sola(i), pasada = !bien && abajo > this.suelo + 14;
			float ancho = (negra(n) ? 15 : 19) * (sola ? .5F : 1);
			this.cristal(p, n, arriba, abajo, ancho, campo, pasada ? .3F : 1);
			if (bien) {
				p.borde(this.medio(n) - ancho / 2 - 1.5F, arriba - 1.5F, ancho + 3, abajo - arriba + 3, 8, 1.4F, Luces.opaco(Luces.BLANCO, .85F * this.cielo(arriba, campo)));
				p.imagenDe("escena/brillo", this.medio(n) - 42, this.suelo - 42, 84, Luces.opaco(color(n), .85F));
			} else if (!pasada && !sola) {
				String letra = this.queTecla(n);
				p.texto("gruesa_10", letra, this.medio(n) - p.mide("gruesa_10", letra) / 2F, Math.min(abajo, this.suelo) - (abajo - arriba < 14 ? 1.3F : 4), Luces.opaco(0xFF0A1024, this.cielo(abajo, campo)));
			}
		}
	}

	private String queTecla(int n) {
		return n >= PRIMERA && n < PRIMERA + TECLAS.length() ? TECLAS.substring(n - PRIMERA, n - PRIMERA + 1) : "";
	}

	private void teclado(Pintor p, float x, float w, float rx, float ry) {
		int espera = this.van >= 0 && this.pieza != null ? Timbre.DO + this.pieza.pasos()[2 * this.van] : -1, sobre = this.tecla(rx, ry);
		float late = .5F + .5F * (float) Math.sin(ahora() / 210.0), y = this.suelo;
		boolean conAcordes = this.conAcordes();
		p.alfa = .93F;
		for (int vuelta = 0; vuelta < 2; vuelta++) {
			for (int n = BAJA; n <= ALTA; n++) {
				if (negra(n) != (vuelta == 1)) {
					continue;
				}
				float[] z = this.sitios[n - BAJA];
				boolean pulsada = this.dedos[n] > 0, esta = n == espera, blanca = vuelta == 0;
				this.brillo[n] = pulsada ? 1 : Math.max(0, this.brillo[n] - this.paso * 3);
				float baja = pulsada ? 2.5F : 0, cx = z[0] + z[2] / 2, luz = this.brillo[n];
				int c = color(n);
				int arriba = blanca ? 0xFFE3E8F4 : sobre == n ? 0xFF4B5474 : 0xFF353D58, abajo = blanca ? sobre == n ? 0xFFFFFFFF : 0xFFFAFBFE : 0xFF141826;
				float viene = esta ? .35F + .45F * late : this.lectura != null ? .85F * this.lectura.viene(n) : 0;
				if (viene > 0) {
					arriba = ARGB.srgbLerp(viene, arriba, 0xFFFFC94D);
					abajo = ARGB.srgbLerp(viene, abajo, 0xFFFFC94D);
				}
				arriba = ARGB.srgbLerp(luz * .7F, arriba, c);
				abajo = ARGB.srgbLerp(luz * .9F, abajo, c);
				if (blanca) {
					p.caja(z[0], z[1], z[2], z[3], 5, 0xFF8E98B3);
					p.caja(z[0], z[1], z[2], z[3] - 4 + baja, 5, arriba, abajo, false);
				} else {
					p.caja(z[0] - 1.5F, z[1], z[2] + 4, z[3] + 3, 4, 0x55000000);
					p.caja(z[0], z[1] - 1, z[2], z[3] + 1, 3, 0xFF06080F);
					p.caja(z[0] + 1.2F, z[1] - 1, z[2] - 2.4F, z[3] - 4.5F + baja, 2.5F, arriba, abajo, false);
				}
				float pie = z[1] + z[3] - 4 + baja;
				boolean deAcorde = conAcordes && n < PRIMERA + OCTAVA && n >= PRIMERA, corta = z[3] <= BLANCA_BREVE;
				String letra = this.queTecla(n);
				// Dos líneas: la letra y, debajo, el acorde o la nota. En una tecla corta, la nota sobra.
				boolean dos = deAcorde || n % OCTAVA == 0 && (letra.isEmpty() || !corta);
				int tinta = blanca ? luz > .5F ? 0xFF10182E : 0xFF39425F : luz > .5F ? 0xFF10182E : 0xFFE8EDFB;
				if (!letra.isEmpty()) {
					String l = blanca && !(dos && corta) ? "gruesa_13" : "gruesa_10";
					p.texto(l, letra, cx - p.mide(l, letra) / 2F, pie - (!blanca ? 7 : !dos ? 9 : corta ? 14 : 17), tinta);
				}
				String nombre = deAcorde ? ACORDES[n - PRIMERA].nombre : "Do";
				if (blanca && dos) {
					p.texto("gruesa_8", nombre, cx - p.mide("gruesa_8", nombre) / 2F, pie - 6, deAcorde ? 0xFF3A62C8 : 0xFF8791AC);
				}
			}
		}
		p.alfa = 1;
		// La línea de luz a la que llegan las notas. La palanca tira de ella como de una cuerda.
		int puntos = this.palanca == 0 ? 4 : 13;
		float[] lx = new float[puntos], ly = new float[puntos], halo = new float[puntos], fina = new float[puntos];
		int[] azul = new int[puntos], clara = new int[puntos];
		for (int i = 0; i < puntos; i++) {
			boolean borde = i == 0 || i == puntos - 1;
			float k = i == 0 ? 0 : i == puntos - 1 ? 1 : .12F + .76F * (i - 1) / (puntos - 3);
			lx[i] = i == 0 ? x - 26 : borde ? x + w + 26 : x + w * k;
			ly[i] = y - 2 - 13 * this.palanca * (float) Math.sin(Math.PI * k);
			halo[i] = borde ? 4 : 15;
			fina[i] = borde ? 1 : 1.6F;
			azul[i] = borde ? 0x006C9CFF : 0x706C9CFF;
			clara[i] = borde ? 0x00DCE8FB : 0xD0DCE8FB;
		}
		p.luz(lx, ly, halo, azul, puntos);
		p.cinta(lx, ly, fina, clara, puntos);
	}

	/** Cómo suena: los sonidos del teclado y los acordes. */
	private List<Opcion> suena() {
		List<Opcion> todas = new ArrayList<>();
		if (this.timbre.electronico()) {
			for (int i = 0; i < SONIDOS.length; i++) {
				int cual = i;
				todas.add(new Opcion(SONIDOS[i], sonido == i, () -> {
					sonido = cual;
					this.gesto(Instrumento.SONIDO, cual, 0);
				}));
			}
		}
		Banda.Oferta o = Banda.oferta();
		Tema otra = Banda.otraParte();
		if (o != null) {
			todas.add(new Opcion("Tocar «" + o.cual().titulo + "» con " + o.quien(), true, Banda::unirse));
		} else if (otra != null) {
			todas.add(new Opcion("Cambiar a " + Conjunta.de(otra).parte(otra).suya, false, Banda::cambiarDeParte));
		}
		if (this.libre() && o == null) {
			todas.add(new Opcion(CON_ACORDES, this.acordes, () -> {
				this.callar();
				this.acordes = !this.acordes;
				this.elegida = ahora();
				this.ultima = 0;
			}));
		}
		if (this.pieza != null) {
			todas.add(new Opcion(AVANZAR, this.avanza, () -> {
				this.avanza = !this.avanza;
				this.reunir();
				// La que está puesta empieza otra vez, tocada así.
				this.poner(this.pieza);
			}));
		}
		return todas;
	}

	private static float mide(Pintor p, List<Opcion> cuales) {
		float mide = 0;
		for (Opcion o : cuales) {
			mide += o.mide(p);
		}
		return mide;
	}

	/** A la izquierda, cómo suena; a la derecha, las teclas de siempre. Sin recuadros; mientras se toca se apartan, y vuelven al mover el ratón. */
	private void opciones(Pintor p, float x, float y, float w, List<Opcion> suena, boolean debajo, float rx, float ry) {
		float bx = x - 4, der = x + w + 2, tope = debajo ? x + w + 4 : der - this.teclas(p, 0, 0, 0, 0, false);
		for (Opcion o : suena) {
			bx += this.opcion(p, bx, y, o, rx, ry);
			// Los acordes, un poco separados de los sonidos.
			bx += o.t.equals(SONIDOS[SONIDOS.length - 1]) ? AIRE : 0;
		}
		if (this.libre() && bx + 50 < tope) {
			bx += this.opcion(p, bx, y, new Opcion(this.timbre.electronico() && sonido == Sintetizador.ORGANO ? "Trémolo" : "Pedal", this.pisado, () -> this.pisar(!this.pedal)), rx, ry);
		}
		float mide = p.mide("gruesa_10", "Fuerza") + 9, fx = bx + AIRE / 2F;
		this.largo = 54;
		if (fx + mide + this.largo + 12 < tope) {
			this.fuerza(p, fx, y, mide, this.opciones);
			this.zonas.add(new Zona(this.barra - 6, y, this.largo + 12, 24, () -> this.regula = true));
		} else {
			// No cabe con las demás: sale sobre las teclas mientras se mueve la rueda.
			float ve = Math.clamp((this.rueda + 1500 - ahora()) / 300F, 0, 1);
			if (ve > 0) {
				this.fuerza(p, x + (w - mide - this.largo) / 2, this.suelo - 42, mide, ve);
			}
		}
		this.teclas(p, der, y + (debajo ? FILA : 0), rx, ry, true);
	}

	/** Lo que mide todo lo de abajo en una fila, con lo más largo de cada cosa. */
	private float caben(Pintor p) {
		float suyas = FUERZA + AIRE;
		for (String o : this.timbre.electronico() ? SONIDOS : new String[0]) {
			suyas += new Opcion(o, false, null).mide(p);
		}
		for (String o : List.of(CON_ACORDES, AVANZAR)) {
			suyas += new Opcion(o, false, null).mide(p);
		}
		Options o = this.minecraft.options;
		return suyas + this.tecla(p, 0, 0, o.keyShift, "Dejar de tocar", "", null, 0, 0, 0, false) + AIRE + this.tecla(p, 0, 0, o.keySwapOffhand, "Tocar juntos", "10 de 10", null, 0, 0, 0, false);
	}

	/** Las mismas que con los demás instrumentos ({@link Salida}): la de las canciones y la de dejarlo. También se pueden pulsar con el ratón. @return lo que ocupan */
	private float teclas(Pintor p, float der, float y, float rx, float ry, boolean pinta) {
		boolean abierta = Cancionero.abierto(this.lista), suena = enCancion();
		float mide = this.tecla(p, der, y, this.minecraft.options.keyShift, abierta ? "Cerrar" : suena ? "Parar la canción" : "Dejar de tocar", "", this::dejarlo, suena ? 1 : this.opciones, rx, ry, pinta);
		if (suena) {
			return mide;
		}
		String cuantas = abierta ? Cancionero.cuantas() : this.lista.cual() + 1 + " de " + this.modos.size();
		return mide + AIRE + this.tecla(p, der - mide - AIRE, y, this.teclaDeCanciones() ? this.minecraft.options.keySwapOffhand : null, abierta ? "Siguiente" : Banda.oferta() != null ? "Tocar juntos" : "Canciones", cuantas, this::canciones, this.opciones, rx, ry, pinta);
	}

	/** @param ve cuánto se ve: mientras suena una canción, la de pararla no se va */
	private float tecla(Pintor p, float der, float y, KeyMapping cual, String dice, String cuantas, Runnable hace, float ve, float rx, float ry, boolean pinta) {
		String letra = cual == null ? "" : Salida.nombre(cual);
		float suya = cual == null ? 0 : Salida.mide(p, letra) + 8, texto = p.mide("gruesa_10", dice), otro = cuantas.isEmpty() ? 0 : p.mide("fina_10", cuantas) + 7, mide = suya + texto + otro;
		if (pinta) {
			Zona z = new Zona(der - mide - 4, y, mide + 8, FILA, () -> this.clic(hace));
			this.zonas.add(z);
			ve *= z.dentro(rx, ry) ? 1 : .8F;
			if (cual != null) {
				Salida.tecla(p, letra, der - mide + suya - 8, y + 16, ve);
			}
			Luces.flota(p, "gruesa_10", dice, der - texto - otro, y + 15.5F, Luces.BLANCO, ve);
			if (otro > 0) {
				Luces.flota(p, "fina_10", cuantas, der - otro + 7, y + 15.5F, Luces.CLARO, .8F * ve);
			}
		}
		return mide;
	}

	private void fuerza(Pintor p, float x, float y, float mide, float ve) {
		float lleno = (fuerza - .2F) / .8F * this.largo;
		this.barra = x + mide;
		Luces.flota(p, "gruesa_10", "Fuerza", x, y + 15.5F, Luces.BLANCO, .75F * ve);
		p.caja(this.barra, y + 11, this.largo, 3, 1.5F, Luces.opaco(Luces.BLANCO, .3F * ve));
		p.caja(this.barra, y + 11, Math.max(3, lleno), 3, 1.5F, Luces.opaco(Luces.ORO, ve));
		p.caja(this.barra + lleno - 4, y + 8.5F, 8, 8, 4, Luces.opaco(Luces.BLANCO, ve));
	}

	/** Solo su nombre. La que está puesta, sobre un cristal; las demás se encienden al pasar por encima. */
	private float opcion(Pintor p, float x, float y, Opcion o, float rx, float ry) {
		boolean puesta = o.puesta;
		Zona z = new Zona(x, y, o.mide(p), FILA, () -> this.clic(o.hace));
		this.zonas.add(z);
		boolean sobre = z.dentro(rx, ry);
		if (puesta || sobre) {
			p.caja(x + 1, y + 1, z.w - 2, 22, 11, Luces.opaco(Luces.BLANCO, (puesta ? .22F : .1F) * this.opciones));
		}
		Luces.flota(p, "gruesa_10", o.t, x + AIRE / 2F, y + 15.5F, puesta ? Luces.ORO : Luces.BLANCO, (puesta || sobre ? 1 : .75F) * this.opciones);
		return z.w;
	}

	private float boton(Pintor p, float x, float y, String t, boolean puesto, float rx, float ry, Runnable hace) {
		Zona z = new Zona(x, y, p.mide("gruesa_10", t) + 22, BOTON, () -> this.clic(hace));
		this.zonas.add(z);
		VentanaPropia.macizo(p, x, y, z.w, BOTON, puesto ? VentanaPropia.BARRA : VentanaPropia.OTRO, puesto ? VentanaPropia.BARRA2 : VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, z.dentro(rx, ry) ? 1 : 0, 0);
		p.texto("gruesa_10", t, x + 11, y + 16, 0xFFFFFFFF);
		return z.w;
	}
}
