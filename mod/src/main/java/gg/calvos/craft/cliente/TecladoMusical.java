package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.red.SuenaPayload;
import gg.calvos.craft.red.TecladoPayload;
import gg.calvos.craft.red.TocarPayload;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Tocar un instrumento de verdad: dos octavas en el teclado del ordenador o con el ratón. La nota dura mientras se mantiene, y si se pulsa otra sin soltar, se ligan.
 * Quien quiera, puede seguir una melodía: la tecla que toca se ilumina y espera.
 */
final class TecladoMusical extends Screen {
	private static final String[] NOMBRES = {"Do", "Do♯", "Re", "Re♯", "Mi", "Fa", "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si"};
	/** La tecla de cada semitono, colocadas como en un piano: la octava grave abajo y la aguda arriba. */
	private static final String TECLAS = "ZSXDCVGBHNJMQ2W3ER5T6Y7UI", ADORNOS = "890";
	private static final int ANCHO = 684, CABECERA = 44, AIRE = 14, BLANCA = 118, NEGRA = 72, BOTON = 28, CINTA = 24, ADORNO = 3400;

	private final Timbre timbre;
	/** Las que tiene pulsadas, por orden: suena la última. */
	private final List<Integer> pulsadas = new ArrayList<>();
	private int suena = -1, raton = -1;
	/** La melodía que sigue, o -1 si toca libre, y por qué nota va. */
	private int melodia = -1, van;
	private boolean completa, cerrado;
	/** El último adorno y cuándo empezó, para que su botón se quede encendido mientras suena. */
	private int adorno = -1;
	private long desde;
	private final float[] brillo = new float[Timbre.NOTAS];
	private float unidad = 1;
	private float[] panel = {0, 0, 0, 0}, aspa = {0, 0, 0, 0};
	private final List<float[]> teclas = new ArrayList<>(), adornos = new ArrayList<>(), melodias = new ArrayList<>();

	private TecladoMusical(Timbre timbre, String nombre) {
		super(Component.literal(nombre));
		this.timbre = timbre;
	}

	static void registrar() {
		PayloadTypeRegistry.serverboundPlay().register(TocarPayload.TYPE, TocarPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SuenaPayload.TYPE, SuenaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(TecladoPayload.TYPE, TecladoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(SuenaPayload.TYPE, (s, contexto) -> VozMusical.recibir(s));
		ClientPlayNetworking.registerGlobalReceiver(TecladoPayload.TYPE, (t, contexto) -> recibir(t));
	}

	private static void recibir(TecladoPayload t) {
		Minecraft m = Minecraft.getInstance();
		Timbre timbre = Timbre.de(t.instrumento());
		if (timbre != null) {
			m.gui.setScreen(new TecladoMusical(timbre, t.nombre()));
		} else if (m.gui.screen() instanceof TecladoMusical s) {
			s.cerrado = true;
			s.onClose();
		}
	}

	// ---- Tocar ----

	private void enviar(byte que, int n) {
		VozMusical.propia(this.timbre, que, n);
		if (ClientPlayNetworking.canSend(TocarPayload.TYPE)) {
			ClientPlayNetworking.send(new TocarPayload(que, (byte) n));
		}
	}

	private void pulsar(int n) {
		if (this.pulsadas.contains(n)) {
			return;
		}
		this.pulsadas.add(n);
		this.enviar(this.suena < 0 ? Timbre.NOTA : Timbre.LIGADA, n);
		this.suena = n;
		this.brillo[n] = 1;
		this.adorno = -1;
		if (this.melodia >= 0) {
			List<Integer> notas = this.notas();
			if (this.completa) {
				this.completa = false;
				this.van = 0;
			}
			if (notas.get(this.van) == n && ++this.van == notas.size()) {
				this.completa = true;
				this.van = 0;
			}
		}
	}

	private void soltar(int n) {
		if (!this.pulsadas.remove((Integer) n) || this.suena != n) {
			return;
		}
		if (this.pulsadas.isEmpty()) {
			this.enviar(Timbre.SOLTAR, 0);
			this.suena = -1;
		} else {
			this.suena = this.pulsadas.getLast();
			this.enviar(Timbre.LIGADA, this.suena);
		}
	}

	private void adornar(int n) {
		if (n < this.timbre.frases().size()) {
			this.pulsadas.clear();
			this.suena = -1;
			this.adorno = n;
			this.desde = System.currentTimeMillis();
			this.enviar(Timbre.FRASE, n);
		}
	}

	private List<Integer> notas() {
		return this.timbre.melodias().get(this.melodia).notas();
	}

	/** Lo que hay escrito en esa tecla: van por su sitio, no por el idioma del teclado. */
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
		int n = TECLAS.indexOf(letra(e.key())), a = ADORNOS.indexOf(letra(e.key()));
		if (n >= 0) {
			this.pulsar(n);
		} else if (a >= 0) {
			this.adornar(a);
		}
		return true;
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		int n = TECLAS.indexOf(letra(e.key()));
		if (n >= 0) {
			this.soltar(n);
		}
		return true;
	}

	/** Las negras están delante de las blancas. */
	private int tecla(float x, float y) {
		for (int n = 0; n < this.teclas.size(); n++) {
			if (negra(n) && dentro(this.teclas.get(n), x, y)) {
				return n;
			}
		}
		for (int n = 0; n < this.teclas.size(); n++) {
			if (dentro(this.teclas.get(n), x, y)) {
				return n;
			}
		}
		return -1;
	}

	private static boolean negra(int n) {
		return NOMBRES[n % 12].endsWith("♯");
	}

	private static int en(List<float[]> zonas, float x, float y) {
		for (int i = 0; i < zonas.size(); i++) {
			if (dentro(zonas.get(i), x, y)) {
				return i;
			}
		}
		return -1;
	}

	private static boolean dentro(float[] z, float x, float y) {
		return x >= z[0] && x < z[0] + z[2] && y >= z[1] && y < z[1] + z[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		float x = (float) e.x() / this.unidad, y = (float) e.y() / this.unidad;
		int n = this.tecla(x, y), a = en(this.adornos, x, y), m = en(this.melodias, x, y);
		if (n >= 0) {
			this.raton = n;
			this.pulsar(n);
		} else if (a >= 0) {
			this.adornar(a);
		} else if (m >= 0) {
			AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
			this.melodia = m - 1;
			this.van = 0;
			this.completa = false;
		} else if (dentro(this.aspa, x, y)) {
			AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
			this.onClose();
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (this.raton >= 0) {
			int n = this.tecla((float) e.x() / this.unidad, (float) e.y() / this.unidad);
			if (n >= 0 && n != this.raton) {
				int antes = this.raton;
				this.raton = n;
				this.pulsar(n);
				this.soltar(antes);
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (this.raton >= 0) {
			this.soltar(this.raton);
			this.raton = -1;
		}
		return true;
	}

	@Override
	public void removed() {
		if (this.suena >= 0) {
			VozMusical.propia(this.timbre, Timbre.SOLTAR, 0);
			this.suena = -1;
		}
		if (!this.cerrado && ClientPlayNetworking.canSend(TocarPayload.TYPE)) {
			ClientPlayNetworking.send(new TocarPayload(Timbre.CERRAR, (byte) 0));
		}
		this.cerrado = true;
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

	private static String nombre(int n) {
		return NOMBRES[n % 12];
	}

	private static void centrado(Pintor p, String letra, String t, float cx, float base, int color) {
		p.texto(letra, t, cx - p.mide(letra, t) / 2F, base, color);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int ratonX, int ratonY, float a) {
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		float rx = ratonX / this.unidad, ry = ratonY / this.unidad;
		VentanaPropia.tintar(Tinte.INDIGO);
		float w = Math.min(ANCHO, p.ancho - 16), h = CABECERA + AIRE + CINTA + 10 + BLANCA + 12 + BOTON + AIRE;
		float x = Math.round((p.ancho - w) / 2), y = Math.round(p.alto - h - 12);
		this.panel = new float[] {x, y, w, h};
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CABECERA, null, 0, 0);
		VentanaPropia.bajoCabecera(p, x, y + CABECERA, w);
		p.texto("gruesa_18", this.title.getString(), x + 18, y + CABECERA / 2F + 6, 0xFFFFFFFF);
		String ayuda = "Mantén la tecla para alargar la nota. Pulsa otra sin soltar para ligarlas.";
		float hueco = w - 90 - p.mide("gruesa_18", this.title.getString());
		p.texto("gruesa_10", p.recortar("gruesa_10", ayuda, hueco), x + 36 + p.mide("gruesa_18", this.title.getString()), y + CABECERA / 2F + 4, VentanaPropia.CIELO);
		this.aspa = new float[] {x + w - 38, y + 8, 28, 28};
		boolean mano = MapaPropio.cerrar(p, x + w - 38, y + 8, dentro(this.aspa, rx, ry));

		float cx = x + AIRE, cw = w - 2 * AIRE, cy = y + CABECERA + AIRE;
		this.cinta(p, cx, cy, cw);
		cy += CINTA + 10;
		this.piano(p, cx, cy, cw, rx, ry);
		cy += BLANCA + 12;

		// Abajo: a la izquierda, los adornos; a la derecha, lo que quiere tocar.
		this.adornos.clear();
		float bx = cx;
		for (int i = 0; i < this.timbre.frases().size(); i++) {
			String t = this.timbre.frases().get(i), tecla = ADORNOS.substring(i, i + 1);
			float bw = p.mide("gruesa_10", t) + 42;
			float[] z = {bx, cy, bw, BOTON};
			this.adornos.add(z);
			boolean sobre = dentro(z, rx, ry);
			VentanaPropia.dorado(p, bx, cy, bw, BOTON, sobre ? 1 : 0, i == this.adorno && System.currentTimeMillis() - this.desde < ADORNO ? 1 : 0);
			p.caja(bx + 6, cy + 5, 17, 15, 4, 0x33000000);
			centrado(p, "gruesa_10", tecla, bx + 14.5F, cy + 16, VentanaPropia.TINTA);
			p.texto("gruesa_10", t, bx + 30, cy + 16, VentanaPropia.TINTA);
			mano |= sobre;
			bx += bw + 6;
		}
		this.melodias.clear();
		List<String> cuales = new ArrayList<>(List.of("Tocar libre"));
		this.timbre.melodias().forEach(m -> cuales.add(m.nombre()));
		float total = -6;
		for (String t : cuales) {
			total += p.mide("gruesa_10", t) + 24 + 6;
		}
		bx = cx + cw - total;
		for (int i = 0; i < cuales.size(); i++) {
			float bw = p.mide("gruesa_10", cuales.get(i)) + 24;
			float[] z = {bx, cy, bw, BOTON};
			this.melodias.add(z);
			boolean sobre = dentro(z, rx, ry), puesta = i - 1 == this.melodia;
			VentanaPropia.macizo(p, bx, cy, bw, BOTON, puesta ? VentanaPropia.BARRA : VentanaPropia.OTRO, puesta ? VentanaPropia.BARRA2 : VentanaPropia.OTRO2, VentanaPropia.FILO_BOTON, sobre ? 1 : 0, 0);
			p.texto("gruesa_10", cuales.get(i), bx + 12, cy + 16, 0xFFFFFFFF);
			mano |= sobre;
			bx += bw + 6;
		}
		p.fin();
		if (mano || this.tecla(rx, ry) >= 0) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	/** Las notas que vienen o, si toca libre, la que suena. */
	private void cinta(Pintor p, float x, float y, float w) {
		VentanaPropia.hueco(p, x, y, w, CINTA);
		float base = y + CINTA / 2F + 4;
		if (this.melodia < 0) {
			String t = this.suena < 0 ? "Toca lo que quieras. Te oyen los jugadores cercanos." : nombre(this.suena) + (this.suena == 24 ? " muy agudo" : this.suena >= 12 ? " agudo" : " grave");
			centrado(p, "gruesa_10", t, x + w / 2, base, this.suena < 0 ? VentanaPropia.SUAVE : VentanaPropia.ORO);
			return;
		}
		if (this.completa) {
			centrado(p, "gruesa_10", "¡Muy bien! Has tocado la melodía completa. Púlsala otra vez para repetirla.", x + w / 2, base, VentanaPropia.VERDE);
			return;
		}
		List<Integer> notas = this.notas();
		String cuenta = this.van + " de " + notas.size();
		p.texto("gruesa_10", cuenta, x + w - 10 - p.mide("gruesa_10", cuenta), base, VentanaPropia.SUAVE);
		float cx = x + 6, fin = x + w - 70;
		for (int i = this.van; i < notas.size() && cx + 34 < fin; i++) {
			boolean ya = i == this.van;
			p.caja(cx, y + 4, 34, CINTA - 8, 5, ya ? VentanaPropia.ORO : VentanaPropia.CARTA);
			centrado(p, "gruesa_10", nombre(notas.get(i)), cx + 17, base, ya ? VentanaPropia.TINTA : VentanaPropia.CIELO);
			cx += 38;
		}
	}

	private void piano(Pintor p, float x, float y, float w, float rx, float ry) {
		int blancas = 15;
		float ancho = w / blancas, negra = Math.round(ancho * .62F);
		int espera = this.melodia >= 0 && !this.completa ? this.notas().get(this.van) : -1, sobre = this.tecla(rx, ry);
		this.teclas.clear();
		for (int n = 0, b = 0; n < Timbre.NOTAS; n++) {
			if (negra(n)) {
				this.teclas.add(new float[] {x + b * ancho - negra / 2, y, negra, NEGRA});
			} else {
				this.teclas.add(new float[] {x + b++ * ancho + 1, y, ancho - 2, BLANCA});
			}
		}
		p.caja(x - 4, y - 5, w + 8, BLANCA + 10, 8, 0xFF10131F);
		for (int vuelta = 0; vuelta < 2; vuelta++) {
			for (int n = 0; n < Timbre.NOTAS; n++) {
				if (negra(n) != (vuelta == 1)) {
					continue;
				}
				boolean pulsada = this.suena == n, esta = espera == n;
				this.brillo[n] = pulsada ? 1 : Math.max(0, this.brillo[n] - .06F);
				float[] z = this.teclas.get(n);
				float baja = pulsada ? 3 : 0, cx = z[0] + z[2] / 2;
				int arriba, abajo, tinta;
				if (vuelta == 0) {
					arriba = esta ? 0xFFFFE9AE : sobre == n ? 0xFFFFFFFF : 0xFFF3F5FB;
					abajo = esta ? 0xFFFFC94D : 0xFFD5DBEA;
					tinta = 0xFF2B3350;
				} else {
					arriba = esta ? 0xFFE59A21 : sobre == n ? 0xFF4A5478 : 0xFF333B57;
					abajo = esta ? 0xFFFFC94D : 0xFF161B2C;
					tinta = esta ? 0xFF3E2608 : 0xFFFFFFFF;
				}
				float luz = this.brillo[n];
				arriba = net.minecraft.util.ARGB.srgbLerp(luz, arriba, 0xFF8FB4FF);
				abajo = net.minecraft.util.ARGB.srgbLerp(luz, abajo, 0xFF4F7DF0);
				if (vuelta == 1) {
					p.caja(z[0] - 1, z[1], z[2] + 3, z[3] + 3, 5, 0x66000000);
				}
				p.caja(z[0], z[1], z[2], z[3], 5, vuelta == 0 ? 0xFF9AA4BD : 0xFF05070D);
				p.caja(z[0], z[1], z[2], z[3] - 5 + baja, 5, arriba, abajo, false);
				float pie = z[1] + z[3] - 5 + baja;
				centrado(p, "gruesa_13", TECLAS.substring(n, n + 1), cx, pie - (vuelta == 0 ? 20 : 10), pulsada ? 0xFFFFFFFF : tinta);
				if (vuelta == 0) {
					centrado(p, "gruesa_8", nombre(n), cx, pie - 8, pulsada ? 0xFFFFFFFF : 0xFF66708F);
				}
			}
		}
	}
}
