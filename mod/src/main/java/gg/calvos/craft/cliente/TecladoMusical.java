package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.juego.Timbre.Melodia;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.TecladoPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/**
 * El teclado de un piano, para tocarlo con las teclas del ordenador o con el ratón: varias notas a la vez, pedal y, si se quiere, acordes con una sola tecla.
 * Lo que suena deja una estela de luz. También se puede seguir una pieza: sus notas caen sobre las teclas y esperan; la otra mano la toca el juego, al ritmo que lleve el jugador.
 */
final class TecladoMusical extends Screen {
	/** Las teclas del ordenador, desde el do grave: abajo, una octava; arriba, lo que sigue. Van por su sitio, no por el idioma del teclado. */
	private static final String TECLAS = "ZSXDCVGBHNJMQ2W3ER5T6Y7UI9O0P";
	/** La nota de la primera de ellas, y las que se ven dibujadas, de do a do. */
	private static final int PRIMERA = 48, BAJA = 36, ALTA = 84, OCTAVA = 12;
	private static final int ANCHO = 748, CABECERA = 42, AIRE = 14, CAMPO = 112, BLANCA = 104, NEGRA = 66, BOTON = 28;
	/** Las teclas, cuando solo se ven ellas. */
	private static final int BLANCA_BREVE = 66, NEGRA_BREVE = 38;
	/** De la nota más grave a la más aguda. */
	private static final int[] COLORES = {0xFF5B8DF5, 0xFF4FC3E8, 0xFF62DDA4, 0xFFFFD25A, 0xFFFF8F6B};
	/** Lo que sube la luz, en unidades por milésima, y lo que mide una nota corriente al caer. */
	private static final float SUBE = .052F, NOTA = 19;
	/** Un tic de una pieza, en milésimas, si el jugador no lleva otro ritmo, y entre cuáles puede llevarlo. */
	private static final float TIC = 50, RAPIDO = 24, LENTO = 115;
	/** Lo que tardan en caer, una tras otra, las notas de un acorde, y lo que el pedal se queda levantado al cambiarlo. */
	private static final int RASGUEO = 9, PEDALADA = 75;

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
	private int raton = -1;
	private boolean acordes, pedal, pisado, cerrado, regula;
	/** Si la prueba ya ha terminado: el teclado sigue a la vista, para que lo que se estaba pulsando no haga otra cosa en el juego. */
	private boolean terminada;
	private long pisa = Long.MAX_VALUE;
	private static float fuerza = .62F;
	/** Al verse de frente, la cámara se pone del lado abierto de la tapa, donde estaría el público: los grados que se aparta y su inclinación. */
	private static final float DEL_PUBLICO = 62, DESDE_ARRIBA = -18;
	private float unidad = 1;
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
	/** Lo que ya ha tocado la otra mano. */
	private int otra;

	/** La cámara de antes de sentarse, y hacia dónde miraba el jugador, mientras se ve de frente. */
	private final CameraType camara = Minecraft.getInstance().options.getCameraType();
	private float[] miraba;

	private TecladoMusical(Timbre timbre, String nombre, int queda) {
		super(Component.literal(nombre));
		this.timbre = timbre;
		this.acaba = queda > 0 ? ahora() + queda * 50L : 0;
		Orquesta.preparar(timbre);
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(TecladoPayload.TYPE, TecladoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(TecladoPayload.TYPE, (t, contexto) -> {
			Timbre timbre = Timbre.de(t.instrumento());
			if (timbre != null) {
				Minecraft.getInstance().gui.setScreen(new TecladoMusical(timbre, t.nombre(), t.queda()));
			}
		});
	}

	/** Lo manda el servidor: se ha acabado la prueba, o ya no lo tiene. */
	static void cerrar() {
		if (Minecraft.getInstance().gui.screen() instanceof TecladoMusical t && !t.terminada) {
			if (t.acaba > 0) {
				t.poner(null);
				t.cerrado = t.terminada = true;
				t.acordes = false;
				t.raton = -1;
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
		// Dos pulsaciones nunca salen iguales.
		f = Math.clamp(f + (float) (Math.random() - .5) * .05F, .08F, 1);
		this.gesto(Instrumento.NOTA, n, f);
		this.apagar(n);
		this.dedos[n]++;
		this.brillo[n] = 1;
		this.estelas.add(new Estela(n, ahora(), f));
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

	/** Una tecla del ordenador. @param i su lugar en TECLAS */
	private void bajar(int tecla, int i) {
		if (this.bajadas.containsKey(tecla)) {
			return;
		}
		if (this.acordes && this.pieza == null && i < OCTAVA) {
			int[] notas = ACORDES[i].notas;
			for (int k = 0; k < notas.length; k++) {
				this.luego.add(new Luego(ahora() + k * RASGUEO, notas[k], fuerza - (k == 0 ? .05F : .13F), -1));
			}
			this.bajadas.put(tecla, notas);
			this.tocarLuego();
		} else {
			this.bajadas.put(tecla, new int[] {PRIMERA + i});
			this.pulsar(PRIMERA + i, fuerza);
		}
	}

	private void subir(int tecla) {
		int[] notas = this.bajadas.remove(tecla);
		if (notas != null) {
			for (int n : notas) {
				if (!this.luego.removeIf(l -> l.dura < 0 && l.n == n)) {
					this.suelta(n);
				}
			}
		}
	}

	private void pulsar(int n, float f) {
		boolean suya = this.van >= 0 && this.pieza != null && Timbre.DO + this.pieza.pasos()[2 * this.van] == n;
		this.nota(n, suya ? f + .07F : f);
		if (suya) {
			this.avanzar();
		}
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

	private void poner(Melodia m) {
		this.callar();
		this.pieza = m;
		this.van = -1;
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

	/** Por qué tic va, para dibujarlo: corre con el ritmo del jugador y espera en cada nota. */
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
		if (e.key() == InputConstants.KEY_ESCAPE) {
			this.onClose();
			return true;
		}
		if (this.terminada) {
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
		int i = TECLAS.indexOf(letra(e.key()));
		if (i >= 0) {
			this.bajar(e.key(), i);
		}
		return true;
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (this.terminada) {
			return true;
		}
		if (e.key() == InputConstants.KEY_SPACE) {
			this.pisar(false);
		}
		this.subir(e.key());
		return true;
	}

	/** Desde sus ojos, desde atrás y de frente, para verse tocar. De frente, la vista se levanta: si no, la cámara quedaría dentro del piano. */
	private void camara() {
		LocalPlayer j = this.minecraft.player;
		CameraType c = this.minecraft.options.getCameraType().cycle();
		this.minecraft.options.setCameraType(c);
		if (c == CameraType.THIRD_PERSON_FRONT) {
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
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		int n = this.terminada ? -1 : this.tecla(x, y);
		if (n >= 0) {
			this.raton = n;
			this.pulsar(n, this.conEl(n, y));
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
		if (this.regula) {
			this.regular(x);
		} else if (this.raton >= 0) {
			int n = this.tecla(x, y);
			if (n >= 0 && n != this.raton) {
				int antes = this.raton;
				this.raton = n;
				this.pulsar(n, this.conEl(n, y) - .06F);
				this.suelta(antes);
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		this.regula = false;
		if (this.raton >= 0) {
			this.suelta(this.raton);
			this.raton = -1;
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		fuerza = Math.clamp(fuerza + (float) Math.signum(dy) * .06F, .2F, 1);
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
		if (!this.terminada) {
			NotasGrabadas.de(this.timbre.clave()).enUso();
			this.apuntes.enviar(this.timbre.clave());
		}
	}

	@Override
	public void removed() {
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

	/** Sin velo: mientras toca se sigue viendo a quien escucha. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
	}

	private static int color(int n) {
		float k = Math.clamp((n - BAJA) / (float) (ALTA - BAJA), 0, 1) * (COLORES.length - 1);
		int i = Math.min((int) k, COLORES.length - 2);
		return ARGB.srgbLerp(k - i, COLORES[i], COLORES[i + 1]);
	}

	private static int opaco(int color, float cuanto) {
		return ARGB.color(Math.round(ARGB.alpha(color) * Math.clamp(cuanto, 0, 1)), color);
	}

	private static void centrado(Pintor p, String letra, String t, float cx, float base, int color) {
		p.texto(letra, t, cx - p.mide(letra, t) / 2F, base, color);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int ratonX, int ratonY, float a) {
		this.tocarLuego();
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		this.zonas.clear();
		float rx = ratonX / this.unidad, ry = ratonY / this.unidad;
		if (!this.terminada && !this.minecraft.options.getCameraType().isFirstPerson()) {
			this.breve(p, rx, ry);
			p.fin();
			if (this.tecla(rx, ry) >= 0) {
				g.requestCursor(CursorTypes.POINTING_HAND);
			}
			return;
		}
		VentanaPropia.tintar(Tinte.INDIGO);
		float w = Math.min(ANCHO, p.ancho - 16), h = CABECERA + 10 + CAMPO + BLANCA + 10 + BOTON + 12;
		float x = Math.round((p.ancho - w) / 2), y = Math.round(p.alto - h - 10);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CABECERA, null, 0, 0);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		String titulo = this.title.getString();
		p.texto("gruesa_18", titulo, x + 18, y + CABECERA / 2F + 6, 0xFFFFFFFF);
		float tx = x + 32 + p.mide("gruesa_18", titulo), hasta = x + w - 50;
		if (this.acaba > 0 && !this.terminada) {
			hasta -= this.queda(p, hasta, y + 11) + 6;
		}
		p.texto("gruesa_10", p.recortar("gruesa_10", this.terminada ? "" : this.ayuda(), hasta - tx), tx, y + CABECERA / 2F + 4, VentanaPropia.CIELO);
		Zona aspa = new Zona(x + w - 36, y + 7, 28, 28, () -> this.clic(this::onClose));
		this.zonas.add(aspa);
		boolean mano = aspa.dentro(rx, ry);
		p.caja(aspa.x, aspa.y, aspa.w, aspa.h, 8, mano ? 0xB0081024 : 0x70081024);
		p.borde(aspa.x, aspa.y, aspa.w, aspa.h, 8, 1, mano ? 0x90FFFFFF : 0x30FFFFFF);
		p.icono("cerrar", aspa.x + 14, aspa.y + 14, 14, 0xFFFFFFFF);

		float cx = x + AIRE, cw = w - 2 * AIRE, cy = y + CABECERA + 10;
		this.colocar(cx, cy + CAMPO, cw, BLANCA, NEGRA);
		p.caja(cx - 4, cy, cw + 8, CAMPO + BLANCA + 4, 9, 0xF00B0F1E, 0xFF10131F, false);
		p.recortar(cx, cy + 1, cw, CAMPO - 1);
		for (int n = BAJA; n <= ALTA; n += OCTAVA) {
			p.caja(this.sitios[n - BAJA][0] - 1.5F, cy, 1, CAMPO, 0, 0x1E9DBBFF);
		}
		if (this.terminada) {
			this.acabada(p, cx + cw / 2, cy, rx, ry);
		} else if (this.pieza == null) {
			this.luces(p, cy);
		} else {
			this.caen(p, cy);
		}
		p.sinRecortar();
		this.teclado(p, cx, cy + CAMPO, cw, rx, ry);
		if (!this.terminada) {
			this.abajo(p, cx, cy + CAMPO + BLANCA + 10, cw, rx, ry);
		}
		mano |= this.zonas.stream().anyMatch(z -> z.dentro(rx, ry));
		p.fin();
		if (mano || !this.terminada && this.tecla(rx, ry) >= 0) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	/** Con la cámara fuera, solo las teclas, junto al borde de abajo: la ventana entera taparía a quien toca. */
	private void breve(Pintor p, float rx, float ry) {
		this.estelas.removeIf(e -> e.hasta >= 0);
		float w = Math.min(ANCHO, p.ancho - 16) - 2 * AIRE, x = (p.ancho - w) / 2, y = p.alto - BLANCA_BREVE - 16;
		this.colocar(x, y, w, BLANCA_BREVE, NEGRA_BREVE);
		p.caja(x - 5, y - 9, w + 10, BLANCA_BREVE + 17, 9, 0xF00B0F1E, 0xFF10131F, false);
		this.teclado(p, x, y, w, rx, ry);
		if (this.acaba > 0) {
			this.queda(p, x + w, y - 36);
		}
	}

	/** Lo que falta para que termine la prueba, en una etiqueta que acaba en esa x. @return su ancho */
	private float queda(Pintor p, float x, float y) {
		String t = "Prueba: " + Math.max(0, Math.ceilDiv(this.acaba - ahora(), 1000)) + " s";
		float w = p.mide("gruesa_10", t) + 18;
		p.caja(x - w, y, w, 20, 10, 0xFFFFDC7C, 0xFFF2AE38, false);
		p.texto("gruesa_10", t, x - w + 9, y + 13.5F, VentanaPropia.TINTA);
		return w;
	}

	private String ayuda() {
		if (this.pieza != null) {
			return this.pieza.nombre() + ", de " + this.pieza.autor() + ". Pulsa la tecla iluminada: la pieza te espera.";
		}
		return this.acordes ? "La fila de abajo toca acordes y la de arriba, la melodía. La barra espaciadora es el pedal." : "Toca con el teclado o con el ratón. La barra espaciadora es el pedal; " + this.minecraft.options.keyTogglePerspective.getTranslatedKeyMessage().getString() + " cambia la cámara.";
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

	/** Al tocar libre, cada nota sube como una luz mientras se mantiene. */
	private void luces(Pintor p, float y) {
		long ahora = ahora();
		this.estelas.removeIf(e -> e.hasta >= 0 && (ahora - e.hasta) * SUBE > CAMPO + 8);
		if (this.estelas.isEmpty()) {
			centrado(p, "gruesa_13", this.acordes ? "Un acorde con cada tecla de abajo" : "Dos manos: abajo, los graves; arriba, los agudos", this.medio(60), y + CAMPO / 2F - 4, 0xB0C9DBF5);
			centrado(p, "fina_12", this.acordes ? "Prueba con Z, B, N y V, y una melodía con las teclas de arriba." : "Activa los acordes para acompañarte con una sola tecla, o elige una pieza.", this.medio(60), y + CAMPO / 2F + 14, 0x90C9DBF5);
			return;
		}
		float suelo = y + CAMPO;
		for (Estela e : this.estelas) {
			float arriba = suelo - (ahora - e.desde) * SUBE, abajo = e.hasta < 0 ? suelo + 6 : suelo - (ahora - e.hasta) * SUBE;
			float g = negra(e.n) ? 9 : 13;
			int c = color(e.n);
			float x = this.medio(e.n) - g / 2, alto = Math.max(abajo - arriba, 4);
			p.caja(x - 2, arriba - 2, g + 4, alto + 4, g / 2 + 2, opaco(c, .12F), opaco(c, .3F), false);
			p.caja(x, arriba, g, alto, g / 2, opaco(c, .45F), opaco(c, .95F), false);
		}
		for (Estela e : this.estelas) {
			if (e.hasta < 0) {
				int halo = Math.round(44 + 40 * e.fuerza);
				p.imagenDe("escena/brillo", this.medio(e.n) - halo / 2F, suelo - halo / 2F, halo, opaco(color(e.n), .8F));
			}
		}
	}

	private void acabada(Pintor p, float medio, float y, float rx, float ry) {
		String ver = "Ver en la tienda", cerrar = "Cerrar";
		float a = p.mide("gruesa_10", ver) + 22, b = p.mide("gruesa_10", cerrar) + 22;
		centrado(p, "gruesa_18", "Prueba terminada", medio, y + CAMPO / 2F - 12, 0xFFFFFFFF);
		float x = medio - (a + 8 + b) / 2;
		this.boton(p, x, y + CAMPO / 2F + 6, ver, true, rx, ry, () -> {
			this.onClose();
			this.minecraft.getConnection().sendCommand("instrumentos ver " + this.timbre.clave());
		});
		this.boton(p, x + a + 8, y + CAMPO / 2F + 6, cerrar, false, rx, ry, this::onClose);
	}

	/** En una pieza, las notas caen hasta su tecla y ahí esperan. */
	private void caen(Pintor p, float y) {
		float suelo = y + CAMPO, tic = this.tic();
		int[] o = this.pieza.otra(), s = this.pieza.pasos();
		for (int i = 0; i < o.length; i += 3) {
			if (o[i + 1] == Melodia.PEDAL || o[i + 1] == Melodia.SIN_PEDAL) {
				continue;
			}
			int n = Timbre.DO + o[i + 1];
			float abajo = suelo - (o[i] - tic) * this.porTic, alto = Math.max(4, o[i + 2] * this.porTic - 2);
			if (abajo > y && abajo - alto < suelo) {
				p.caja(this.medio(n) - 4, abajo - alto, 8, alto, 4, 0x668FA6D8, 0x908FA6D8, false);
			}
		}
		for (int i = 0; i < this.inicio.length; i++) {
			if (s[2 * i] == Timbre.SILENCIO) {
				continue;
			}
			int n = Timbre.DO + s[2 * i], c = color(n);
			float abajo = suelo - (this.inicio[i] - tic) * this.porTic, alto = Math.max(9, s[2 * i + 1] * this.porTic - 2);
			if (abajo < y || abajo - alto > suelo) {
				continue;
			}
			float g = negra(n) ? 15 : 19, x = this.medio(n) - g / 2;
			p.caja(x - 1.5F, abajo - alto - 1.5F, g + 3, alto + 3, 6.5F, opaco(c, .22F));
			p.caja(x, abajo - alto, g, alto, 5, opaco(ARGB.srgbLerp(.25F, c, 0xFFFFFFFF), .95F), opaco(c, .95F), false);
			if (i == this.van) {
				float late = .5F + .5F * (float) Math.sin(ahora() / 170.0);
				p.borde(x - 1.5F, abajo - alto - 1.5F, g + 3, alto + 3, 6.5F, 1.3F, opaco(0xFFFFFFFF, .35F + .6F * late));
			}
			if (abajo <= suelo + .5F) {
				centrado(p, "gruesa_10", this.queTecla(n), x + g / 2, abajo - (alto < 13 ? .8F : 5), 0xFF141B33);
			}
		}
		if (this.completa() && tic > this.total) {
			String t = "¡Muy bien! Has tocado la pieza completa.";
			float tw = p.mide("gruesa_13", t) + 32, tx = this.medio(60) - tw / 2;
			p.caja(tx, y + CAMPO / 2F - 14, tw, 28, 14, 0xFFFFDC7C, 0xFFF2AE38, false);
			p.texto("gruesa_13", t, tx + 16, y + CAMPO / 2F + 5, VentanaPropia.TINTA);
		}
	}

	private String queTecla(int n) {
		return n >= PRIMERA && n < PRIMERA + TECLAS.length() ? TECLAS.substring(n - PRIMERA, n - PRIMERA + 1) : "";
	}

	private void teclado(Pintor p, float x, float y, float w, float rx, float ry) {
		int espera = this.van >= 0 && this.pieza != null ? Timbre.DO + this.pieza.pasos()[2 * this.van] : -1, sobre = this.tecla(rx, ry);
		float late = .5F + .5F * (float) Math.sin(ahora() / 170.0);
		boolean conAcordes = this.acordes && this.pieza == null;
		for (int vuelta = 0; vuelta < 2; vuelta++) {
			for (int n = BAJA; n <= ALTA; n++) {
				if (negra(n) != (vuelta == 1)) {
					continue;
				}
				float[] z = this.sitios[n - BAJA];
				boolean pulsada = this.dedos[n] > 0, esta = n == espera, blanca = vuelta == 0;
				this.brillo[n] = pulsada ? 1 : Math.max(0, this.brillo[n] - .05F);
				float baja = pulsada ? 2.5F : 0, cx = z[0] + z[2] / 2, luz = this.brillo[n];
				int c = color(n);
				int arriba = blanca ? 0xFFE9ECF5 : sobre == n ? 0xFF4B5474 : 0xFF353D58, abajo = blanca ? sobre == n ? 0xFFFFFFFF : 0xFFFAFBFE : 0xFF141826;
				if (esta) {
					arriba = ARGB.srgbLerp(.35F + .45F * late, arriba, 0xFFFFC94D);
					abajo = ARGB.srgbLerp(.35F + .45F * late, abajo, 0xFFFFC94D);
				}
				arriba = ARGB.srgbLerp(luz * .55F, arriba, c);
				abajo = ARGB.srgbLerp(luz * .9F, abajo, c);
				if (blanca) {
					p.caja(z[0], z[1], z[2], z[3], 4, 0xFF8E98B3);
					p.caja(z[0], z[1] - 4, z[2], z[3] + baja, 4, arriba, abajo, false);
				} else {
					p.caja(z[0] - 1.5F, z[1] - 4, z[2] + 4, z[3] + 7, 4, 0x55000000);
					p.caja(z[0], z[1] - 4, z[2], z[3] + 4, 3, 0xFF06080F);
					p.caja(z[0] + 1.2F, z[1] - 4, z[2] - 2.4F, z[3] - 1.5F + baja, 2.5F, arriba, abajo, false);
				}
				float pie = z[1] + z[3] - 4 + baja;
				boolean deAcorde = conAcordes && n < PRIMERA + OCTAVA && n >= PRIMERA, corta = z[3] <= BLANCA_BREVE;
				String letra = this.queTecla(n);
				// Dos líneas: la letra y, debajo, el acorde o la nota. En una tecla corta, la nota sobra.
				boolean dos = deAcorde || n % OCTAVA == 0 && (letra.isEmpty() || !corta);
				int tinta = blanca ? luz > .5F ? 0xFF10182E : 0xFF39425F : luz > .5F ? 0xFF10182E : 0xFFE8EDFB;
				if (!letra.isEmpty()) {
					centrado(p, blanca && !(dos && corta) ? "gruesa_13" : "gruesa_10", letra, cx, pie - (!blanca ? 7 : !dos ? 9 : corta ? 14 : 17), tinta);
				}
				if (blanca && deAcorde) {
					centrado(p, "gruesa_8", ACORDES[n - PRIMERA].nombre, cx, pie - 6, 0xFF3A62C8);
				} else if (blanca && dos) {
					centrado(p, "gruesa_8", "Do", cx, pie - 6, 0xFF8791AC);
				}
			}
		}
		// El fieltro rojo que asoma detrás de las teclas.
		p.caja(x, y - 4, w, 4, 0, 0xFF5E1424, 0xFF9C2438, false);
		p.caja(x, y, w, 5, 0, 0x50000000, 0x00000000, false);
	}

	/** A la izquierda, cómo suena; a la derecha, qué se toca. */
	private void abajo(Pintor p, float x, float y, float w, float rx, float ry) {
		float bx = x;
		boolean libre = this.pieza == null;
		List<Melodia> piezas = this.timbre.melodias();
		float total = p.mide("gruesa_10", "Tocar libre") + 22;
		for (Melodia m : piezas) {
			total += p.mide("gruesa_10", m.nombre()) + 22 + 5;
		}
		if (libre) {
			bx += this.boton(p, bx, y, "Acordes: " + (this.acordes ? "sí" : "no"), this.acordes, rx, ry, () -> {
				this.callar();
				this.acordes = !this.acordes;
			}) + 6;
			if (bx + 60 < x + w - total) {
				bx += this.boton(p, bx, y, "Pedal", this.pisado, rx, ry, () -> this.pisar(!this.pedal)) + 10;
			}
		}
		this.barra = bx + p.mide("gruesa_10", "Fuerza") + 8;
		this.largo = 54;
		if (this.barra + this.largo + 8 < x + w - total) {
			p.texto("gruesa_10", "Fuerza", bx, y + 17, VentanaPropia.CIELO);
			float lleno = (fuerza - .2F) / .8F * this.largo;
			p.caja(this.barra, y + 11, this.largo, 6, 3, 0x80060A18);
			p.caja(this.barra, y + 11, Math.max(6, lleno), 6, 3, VentanaPropia.ORO);
			p.caja(this.barra + lleno - 5, y + 9, 10, 10, 5, 0xFFFFFFFF);
			this.zonas.add(new Zona(this.barra - 6, y + 2, this.largo + 12, 24, () -> this.regula = true));
		}

		bx = x + w - total;
		bx += this.boton(p, bx, y, "Tocar libre", libre, rx, ry, () -> this.poner(null)) + 5;
		for (Melodia m : piezas) {
			bx += this.boton(p, bx, y, m.nombre(), this.pieza == m, rx, ry, () -> this.poner(m)) + 5;
		}
	}

	private float boton(Pintor p, float x, float y, String t, boolean puesto, float rx, float ry, Runnable hace) {
		Zona z = new Zona(x, y, p.mide("gruesa_10", t) + 22, BOTON, () -> this.clic(hace));
		this.zonas.add(z);
		VentanaPropia.macizo(p, x, y, z.w, BOTON, puesto ? VentanaPropia.BARRA : VentanaPropia.OTRO, puesto ? VentanaPropia.BARRA2 : VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, z.dentro(rx, ry) ? 1 : 0, 0);
		p.texto("gruesa_10", t, x + 11, y + 16, 0xFFFFFFFF);
		return z.w;
	}
}
