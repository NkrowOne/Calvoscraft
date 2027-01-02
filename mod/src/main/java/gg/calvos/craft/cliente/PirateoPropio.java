package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.red.PirateoClic;
import gg.calvos.craft.red.PirateoPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.AABB;

/**
 * La prueba del aparato pirata con el modpack: a la izquierda, el maletín con el tiempo que queda; a la derecha, su pantalla. Qué se ve y si se acierta lo decide el servidor (juego/Pirateo.java).
 * La luz del pulso la mueve esta ventana, para que no vaya a saltos: él solo dice desde cuándo corre, y cada segundo se ajusta.
 */
public final class PirateoPropio extends Screen {
	private static final int CABECERA = 54, MARGEN = 14, ENTRE = 9;
	/** Los cuatro colores, en el orden de juego/Pirateo.java: el claro, el suyo y el del canto. Cada uno lleva su figura, para quien no los distingue. */
	private static final int[][] COLORES = {{0xFFFF8676, 0xFFC42E2C, 0xFF5C1018}, {0xFF96EC8C, 0xFF2C9246, 0xFF0C4424}, {0xFF82BAFF, 0xFF265CC8, 0xFF0E2468}, {0xFFFFE688, 0xFFD6981C, 0xFF7A4808}};
	private static final String[] FORMAS = {"escena/forma_rojo", "escena/forma_verde", "escena/forma_azul", "escena/forma_amarillo"};
	private static final int BLANCO = 0xFFFFFFFF, LUZ = 0xFF7CF2E6, SUAVE = 0xFFA6DDE0, TENUE = 0xFF5E9CA3, ORO = 0xFFFFD66E, VERDE = 0xFF7BE39A, CORAL = 0xFFFF8A80, CRISTAL = 0xFF0D3038, CRISTAL2 = 0xFF04151B, ACERO = 0xFF5A6674, ACERO2 = 0xFF262D38;
	/** Lo que dura el destello de acertar o fallar, lo que tarda en salir una tecla y lo que se ve el final, en milisegundos. */
	private static final float DESTELLA = 420, SALE = 150, GANA = 1700, PIERDE = 3200;
	private static final float TIC = 50;

	private record Zona(float x, float y, float w, float h, Runnable que) {
	}

	/** Lo último que ha contado el servidor y, cuando ha terminado, lo que había justo antes. */
	private PirateoPayload p0, previa;
	/** Cuándo llegó lo último, desde cuándo corre la luz o los botones, cuándo se acertó, se falló y se pulsó, y cuándo salieron estos botones. */
	private long llega, corre, bien, mal, pulsado, pedido, salen, fin;
	/** Cuánto va el reloj de aquí por delante del servidor, en milisegundos, según los últimos avisos: el que menos diga es el que menos ha tardado en llegar. */
	private final long[] relojes = new long[8];
	private int avisos;
	private int tecla = -1;
	/** Dónde se ha parado la luz y cuál era la zona, mientras el servidor contesta. */
	private float parada = -1;
	private int paradaZona;
	private VitrinaPropia.Figura maletin;
	private final List<Zona> zonas = new ArrayList<>();
	private float unidad = 1, ratonX, ratonY, x0, y0;
	private int w, h;
	private boolean mano;

	private PirateoPropio(PirateoPayload m) {
		super(Component.literal("Piratear el Centinela"));
		this.p0 = m;
		this.llega = this.cuando(m);
		this.salen = Util.getMillis();
		this.corre = this.llega - (long) (m.lleva() * TIC);
	}

	/** A qué hora de aquí lo ha mandado el servidor, aunque haya tardado en llegar. */
	private long cuando(PirateoPayload m) {
		this.relojes[this.avisos++ % this.relojes.length] = Util.getMillis() - 50L * m.reloj();
		long menos = this.relojes[0];
		for (int k = 1; k < Math.min(this.avisos, this.relojes.length); k++) {
			menos = Math.min(menos, this.relojes[k]);
		}
		return menos + 50L * m.reloj();
	}

	// ---- Lo que cuenta el servidor ----

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PirateoPayload.TYPE, PirateoPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PirateoClic.TYPE, PirateoClic.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(PirateoPayload.TYPE, (m, contexto) -> recibir(m));
	}

	private static void recibir(PirateoPayload m) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof PirateoPropio v) {
			if (m.que() == PirateoPayload.CIERRA) {
				v.onClose();
			} else {
				v.poner(m);
			}
		} else if (m.que() == PirateoPayload.ABRE) {
			mc.gui.setScreen(new PirateoPropio(m));
		}
	}

	private void poner(PirateoPayload m) {
		PirateoPayload antes = this.p0;
		long ahora = Util.getMillis(), manda = this.cuando(m), corre = manda - (long) (m.lleva() * TIC);
		if (this.acabada(antes)) {
			return;
		}
		this.p0 = m;
		this.llega = manda;
		boolean otra = m.fase() != antes.fase() || m.ronda() != antes.ronda() || m.perdona() != antes.perdona() || m.fase() == PirateoPayload.REFLEJOS && m.van() != antes.van();
		// El aviso de cada segundo llega unos milisegundos antes o después: con tan poco, la luz no se toca.
		if (otra || Math.abs(corre - this.corre) > 1.5F * TIC) {
			this.corre = corre;
		}
		if (this.acabada(m)) {
			this.fin = ahora;
			this.previa = antes;
			this.parada = -1;
			return;
		}
		if (otra && m.fase() != PirateoPayload.LEE && antes.fase() != PirateoPayload.LEE) {
			if (m.ronda() > antes.ronda() || m.fase() == PirateoPayload.REFLEJOS && m.van() > antes.van()) {
				this.bien = ahora;
			} else if (antes.perdona() && !m.perdona()) {
				this.mal = ahora;
			}
		}
		if (otra) {
			this.salen = ahora;
		}
		if (otra || m.van() != antes.van()) {
			this.pedido = 0;
		}
	}

	private boolean acabada(PirateoPayload m) {
		return m.que() == PirateoPayload.SUPERADA || m.que() == PirateoPayload.FALLADA;
	}

	/** Los tics que quedan ahora mismo. */
	private float tics() {
		return Math.max(0, this.p0.tics() - (Util.getMillis() - this.llega) / TIC);
	}

	private void decir(int que, int cual) {
		if (ClientPlayNetworking.canSend(PirateoClic.TYPE)) {
			ClientPlayNetworking.send(new PirateoClic(que, cual));
		}
	}

	/** Mientras no conteste a lo último, no se le manda otra cosa. */
	private boolean espera() {
		return Util.getMillis() - this.pedido < 600;
	}

	private void empezar() {
		if (!this.espera()) {
			this.pedido = Util.getMillis();
			this.decir(PirateoClic.EMPIEZA, 0);
		}
	}

	private void pulsar(int cual) {
		if (!this.espera()) {
			this.pedido = this.pulsado = Util.getMillis();
			this.tecla = cual;
			this.decir(PirateoClic.PULSA, cual);
		}
	}

	private void parar() {
		if (!this.espera() && this.van() > 0) {
			this.pedido = this.pulsado = Util.getMillis();
			this.parada = this.luz();
			this.paradaZona = this.p0.zona();
			this.decir(PirateoClic.PARA, (int) this.van());
		}
	}

	@Override
	public void tick() {
		if (this.fin > 0 && Util.getMillis() - this.fin > (this.p0.que() == PirateoPayload.SUPERADA ? GANA : PIERDE)) {
			this.onClose();
		}
	}

	@Override
	public void removed() {
		if (this.fin == 0) {
			this.decir(PirateoClic.CIERRA, 0);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		if (this.fin > 0) {
			this.onClose();
			return true;
		}
		float x = (float) e.x() / this.unidad - this.x0, y = (float) e.y() / this.unidad - this.y0;
		for (Zona q : this.zonas) {
			if (x >= q.x && x < q.x + q.w && y >= q.y && y < q.y + q.h) {
				q.que.run();
				break;
			}
		}
		return true;
	}

	/** La barra espaciadora, o Intro, hace lo del botón grande: empezar y parar la luz. */
	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() != InputConstants.KEY_SPACE && !Campo.intro(e)) {
			return super.keyPressed(e);
		}
		if (this.fin > 0) {
			this.onClose();
		} else if (this.p0.fase() == PirateoPayload.LEE) {
			AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
			this.empezar();
		} else if (this.p0.fase() == PirateoPayload.PULSO) {
			this.parar();
		}
		return true;
	}

	// ---- El dibujo ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
		this.extractBlurredBackground(g);
	}

	private boolean zona(float x, float y, float w, float h, Runnable que) {
		boolean encima = this.ratonX >= x && this.ratonX < x + w && this.ratonY >= y && this.ratonY < y + h;
		if (que != null) {
			this.zonas.add(new Zona(x, y, w, h, que));
			this.mano |= encima;
		}
		return encima;
	}

	private static float destello(long desde) {
		return Mth.clamp(1 - (Util.getMillis() - desde) / DESTELLA, 0, 1);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		this.w = Math.min(p.ancho - 32, VitrinaPropia.ANCHO);
		this.h = Math.min(p.alto - 24, VitrinaPropia.ALTO);
		this.x0 = Math.round((p.ancho - this.w) / 2F);
		this.y0 = Math.round((p.alto - this.h) / 2F);
		this.ratonX = raton / this.unidad - this.x0;
		this.ratonY = altura / this.unidad - this.y0;
		this.zonas.clear();
		this.mano = false;
		VentanaPropia.tintar(Tinte.ACERO);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		p.girar(this.x0, this.y0, 1, 0);
		VentanaPropia.marco(p, 0, 0, this.w, this.h);
		this.cabecera(p);
		float y = CABECERA + MARGEN, alto = this.h - CABECERA - 2 * MARGEN, izq = Math.clamp(this.w * .29F, 224, 262);
		this.aparato(g, p, MARGEN, y, izq, alto);
		this.pantalla(p, 2 * MARGEN + izq, y, this.w - 3 * MARGEN - izq, alto);
		p.soltar();
		p.fin();
		if (this.mano) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	private void cabecera(Pintor p) {
		VentanaPropia.cabecera(p, 0, 0, this.w, CABECERA, "noche_c", 420, 52);
		VentanaPropia.bajoCabecera(p, 0, CABECERA, this.w);
		p.objeto(VitrinaPropia.objeto("base/icono_pirata"), 40, 27, 42);
		p.texto("gruesa_18", "Piratear el Centinela", 74, 26, BLANCO);
		p.desde("fina_12", this.que(), 74, 43, this.w - 140, VentanaPropia.ACOMPANA);
		MapaPropio.cerrar(p, this.w - 41, 13, this.zona(this.w - 41, 13, 28, 28, this::onClose));
	}

	private String que() {
		return this.fin > 0 ? "La prueba ha terminado" : switch (this.p0.fase()) {
			case PirateoPayload.MIRA -> "Memoriza los colores";
			case PirateoPayload.REPITE -> "Repite la secuencia en el mismo orden";
			case PirateoPayload.PULSO -> "Para la luz en la casilla verde";
			case PirateoPayload.REFLEJOS -> "Pulsa lo que se pide";
			default -> "Te ha tocado la prueba de " + this.p0.nombre().toLowerCase(Locale.ROOT);
		};
	}

	// ---- El maletín ----

	private void aparato(GuiGraphicsExtractor g, Pintor p, float x, float y, float w, float h) {
		float bajo = 104, alto = h - bajo - ENTRE, bloque = Math.min(w / 2.6F, alto / 2.5F), medio = x + w / 2;
		int luz = this.fin > 0 ? this.p0.que() == PirateoPayload.SUPERADA ? VERDE : CORAL : ARGB.srgbLerp(destello(this.mal), ARGB.srgbLerp(destello(this.bien), LUZ, VERDE), CORAL);
		float pies = VitrinaPropia.tarima(p, x, y, w, alto, medio, bloque, luz);
		if (this.maletin == null) {
			this.maletin = new VitrinaPropia.Figura(VitrinaPropia.objeto("base/aparato"));
		}
		AABB m = this.maletin.medidas;
		if (m != null) {
			VitrinaPropia.sombra(p, medio, pies, 1.5F * bloque);
			float vuelta = 16 * Mth.sin(Util.getMillis() % 3_600_000 / 2400F), lado = 1.12F * bloque;
			VitrinaPropia.pieza(g, p, this.maletin, this.x0 + x, this.y0 + y, w, alto, this.x0 + medio, this.y0 + pies, (float) m.minY, lado, 20, vuelta);
			int halo = Math.round(1.7F * bloque);
			p.imagenDe("escena/brillo", medio - halo / 2F, pies - .95F * bloque - halo / 2F, halo, halo, ARGB.color(Math.round(70 + 20 * Mth.sin(Util.getMillis() / 300F)), luz));
		}
		VitrinaPropia.enmarcar(p, x, y, w, alto, luz);
		// Debajo, el tiempo y lo que se puede fallar.
		float by = y + h - bajo, cx = x + 52, cy = by + bajo / 2;
		VentanaPropia.hueco(p, x, by, w, bajo);
		boolean acabada = this.fin > 0 && this.previa != null, gana = this.p0.que() == PirateoPayload.SUPERADA;
		PirateoPayload q = acabada ? this.previa : this.p0;
		float quedan = this.tics();
		int s = Mth.ceil(quedan / 20), color = acabada ? gana ? VERDE : CORAL : s <= 5 ? CORAL : q.fase() == PirateoPayload.LEE ? ORO : LUZ;
		float late = s <= 5 && !acabada ? .5F + .5F * Mth.sin(Util.getMillis() / 90F) : 0;
		p.imagenDe("escena/brillo", cx - 62, cy - 62, 124, 124, ARGB.color(Math.round(46 + 50 * late), color));
		RuletaPropia.anillo(p, cx, cy, 34, 1, 0x60000000);
		RuletaPropia.anillo(p, cx, cy, 34, acabada ? 1 : Mth.clamp(quedan / Math.max(1, q.habia()), 0, 1), color);
		if (acabada) {
			trazo(p, cx, cy, 24, gana, 1, color);
		} else {
			RuletaPropia.centro(p, "gruesa_26", String.valueOf(s), cx, cy - 3, BLANCO);
			RuletaPropia.centro(p, "fina_10", "segundos", cx, cy + 15, SUAVE);
		}
		float tx = x + 104, tw = w - 114, otra = by + (acabada ? 72 : 27);
		boolean aciertos = q.cuantos() > 0 && q.fase() != PirateoPayload.LEE;
		if (acabada || q.rondas() == 0 && !aciertos) {
			p.desde("gruesa_10", "Prueba", tx, by + 27, tw, SUAVE);
			p.desde("gruesa_18", q.nombre(), tx, by + 48, tw, BLANCO);
		}
		if (q.rondas() > 0) {
			p.desde("gruesa_10", "Rondas", tx, otra, tw, SUAVE);
			for (int k = 0; k < q.rondas(); k++) {
				this.piloto(p, tx + 9 + k * 24, otra + 15, gana || k < q.ronda(), !acabada && k == q.ronda());
			}
		} else if (aciertos) {
			p.desde("gruesa_10", "Aciertos", tx, otra, tw, SUAVE);
			p.desde(acabada ? "fina_12" : "gruesa_18", (gana ? q.cuantos() : q.van()) + " de " + q.cuantos(), tx, otra + (acabada ? 15 : 21), tw, BLANCO);
		}
		if (!acabada) {
			p.desde("gruesa_10", "Puedes fallar", tx, by + 72, tw, SUAVE);
			p.desde("fina_12", q.perdona() ? "Una vez" : "Ninguna vez", tx, by + 87, tw, q.perdona() ? BLANCO : CORAL);
		}
	}

	/** Una luz de las rondas. */
	private void piloto(Pintor p, float x, float y, boolean hecha, boolean ahora) {
		int color = hecha ? VERDE : ahora ? ORO : TENUE;
		if (hecha || ahora) {
			p.imagenDe("escena/brillo", x - 17, y - 17, 34, 34, ARGB.color(hecha ? 130 : Math.round(90 + 50 * Mth.sin(Util.getMillis() / 220F)), color));
		}
		p.caja(x - 8, y - 8, 16, 16, 8, 0xFF10181E);
		p.caja(x - 6, y - 6, 12, 12, 6, hecha || ahora ? ARGB.srgbLerp(.35F, color, BLANCO) : 0xFF27424A, hecha || ahora ? color : 0xFF1A2E35, false);
	}

	// ---- Su pantalla ----

	private void pantalla(Pintor p, float x, float y, float w, float h) {
		// El marco de acero, con sus tornillos, y el cristal.
		p.caja(x, y + 2, w, h, 14, 0x60000000);
		p.caja(x, y, w, h, 14, ACERO, ACERO2, false);
		p.caja(x + 14, y + 1, w - 28, 1, 0, 0x50FFFFFF);
		for (int k = 0; k < 4; k++) {
			float tx = k % 2 == 0 ? x + 8 : x + w - 8, ty = k < 2 ? y + 8 : y + h - 8;
			p.caja(tx - 2.5F, ty - 2.5F, 5, 5, 2.5F, 0xFF8C98A6, 0xFF3A424E, false);
		}
		float b = 13;
		x += b;
		y += b;
		w -= 2 * b;
		h -= 2 * b;
		float si = destello(this.bien), no = destello(this.mal);
		int filo = ARGB.srgbLerp(no, ARGB.srgbLerp(si, 0xFF2B6B74, VERDE), CORAL);
		p.caja(x - 1.5F, y - 1.5F, w + 3, h + 3, 10, filo);
		p.caja(x, y, w, h, 9, CRISTAL, CRISTAL2, false);
		p.recortar(x, y, w, h);
		int luz = this.fin > 0 ? this.p0.que() == PirateoPayload.SUPERADA ? VERDE : CORAL : ARGB.srgbLerp(no, ARGB.srgbLerp(si, 0xFF2FA6A8, VERDE), CORAL), halo = Math.round(w * 1.1F);
		p.imagenDe("escena/brillo", x + w / 2 - halo / 2F, y + h * .46F - halo / 2F, halo, halo, ARGB.color(Math.round(70 + 60 * Math.max(si, no)), luz));
		for (float ly = y + 3; ly < y + h; ly += 5) {
			p.caja(x, ly, w, 1, 0, 0x0CFFFFFF);
		}
		p.sinRecortar();
		if (this.fin > 0) {
			this.final_(p, x, y, w, h);
			return;
		}
		switch (this.p0.fase()) {
			case PirateoPayload.MIRA -> this.mira(p, x, y, w, h);
			case PirateoPayload.REPITE -> this.repite(p, x, y, w, h);
			case PirateoPayload.PULSO -> this.pulso(p, x, y, w, h);
			case PirateoPayload.REFLEJOS -> this.reflejos(p, x, y, w, h);
			default -> this.lee(p, x, y, w, h);
		}
	}

	/** En qué consiste, con una muestra que se mueve, y el botón de empezar. */
	private void lee(Pintor p, float x, float y, float w, float h) {
		float medio = x + w / 2, by = y + h - 78;
		p.centrado("gruesa_26", this.p0.nombre(), medio, y + 42, w - 40, BLANCO);
		float my = y + 42 + (by - 62 - y - 42) * .46F;
		int t = (int) (Util.getMillis() / 560 % 5);
		switch (this.p0.nombre().charAt(0)) {
			case 'P' -> {
				float cada = 34, tx = medio - 4.5F * cada;
				float u = Util.getMillis() % 3_200 / 200F, v = u <= 8 ? u : 16 - u;
				this.carril(p, tx, my - 21, cada, 42, 9, 5, v, 0);
			}
			case 'R' -> {
				for (int k = 0; k < 4; k++) {
					this.boton(p, medio - 4 * 37 + k * 74 + 4, my - 30, 66, 60, k, (k + 2) % 4, k == t, 0);
				}
			}
			default -> {
				for (int k = 0; k < 4; k++) {
					this.figura(p, k, medio - 1.5F * 64 + k * 64, my, k == t ? 50 : 38, k == t ? 1 : .34F);
				}
			}
		}
		for (int k = 0; k < this.p0.textos().size(); k++) {
			p.centrado("fina_14", this.p0.textos().get(k), medio, by - 54 + k * 19, w - 30, k == this.p0.textos().size() - 1 ? ORO : 0xFFE4F6F7);
		}
		boolean encima = this.zona(medio - 120, by + 4, 240, 42, () -> {
			AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
			this.empezar();
		});
		VentanaPropia.dorado(p, medio - 120, by + 4, 240, 42, encima ? 1 : 0, this.espera() ? 1 : 0);
		p.centrado("gruesa_15", "Empezar", medio, by + 29, 220, VentanaPropia.TINTA);
		int s = Mth.ceil(this.tics() / 20);
		p.centrado("fina_12", "Empieza antes de " + (s == 1 ? "1 segundo" : s + " segundos") + " o perderás el aparato", medio, by + 65, w - 30, s <= 5 ? CORAL : SUAVE);
	}

	// ---- La secuencia ----

	/** Cada color, grande y de uno en uno. */
	private void mira(Pintor p, float x, float y, float w, float h) {
		float medio = x + w / 2, cy = y + h * .47F;
		p.centrado("gruesa_18", "Ronda " + (this.p0.ronda() + 1) + " de " + this.p0.rondas(), medio, y + 34, w - 30, SUAVE);
		float lado = Math.min(h * .46F, 168);
		p.caja(medio - lado * .66F, cy - lado * .66F, lado * 1.32F, lado * 1.32F, lado * .66F, 0x40000000);
		if (!this.p0.colores().isEmpty()) {
			this.figura(p, this.p0.colores().getFirst(), medio, cy, lado, 1);
		}
		this.huecos(p, medio, y + h - 32, this.p0.cuantos(), this.p0.van(), true);
	}

	/** Los huecos de la secuencia. @param van por cuál va. @param mira si se está enseñando: solo se ve cuál es, no de qué color */
	private void huecos(Pintor p, float medio, float y, int cuantos, int van, boolean mira) {
		float cada = 38;
		for (int k = 0; k < cuantos; k++) {
			float cx = medio + (k - (cuantos - 1) / 2F) * cada;
			boolean ahora = k == van;
			p.caja(cx - 15, y - 15, 30, 30, 8, 0x90020A0E);
			p.borde(cx - 15, y - 15, 30, 30, 8, 1, ahora ? LUZ : 0xFF2B6B74);
			if (!mira && k < van) {
				this.figura(p, this.p0.colores().get(k), cx, y, 23, 1);
			} else if (ahora) {
				p.caja(cx - 4, y - 4, 8, 8, 4, ARGB.color(Math.round(mira ? 255 : 150 + 90 * Mth.sin(Util.getMillis() / 160F)), LUZ));
			}
		}
	}

	private void repite(Pintor p, float x, float y, float w, float h) {
		float medio = x + w / 2, arriba = y + 70;
		this.huecos(p, medio, y + 36, this.p0.cuantos(), this.p0.van(), false);
		float e = 10, bw = (w - 3 * 14) / 2, bh = (y + h - 14 - arriba - e) / 2;
		for (int k = 0; k < 4; k++) {
			int n = k;
			float bx = x + 14 + k % 2 * (bw + 14), by = arriba + k / 2 * (bh + e);
			boolean encima = this.zona(bx, by, bw, bh, () -> this.pulsar(n));
			this.boton(p, bx, by, bw, bh, k, k, encima, this.tecla == k ? Mth.clamp(1 - (Util.getMillis() - this.pulsado) / 260F, 0, 1) : 0);
		}
	}

	// ---- El pulso ----

	/** Cuántos tics lleva corriendo la luz. */
	private float van() {
		return (Util.getMillis() - this.corre) / TIC;
	}

	/** En qué casilla está: va y vuelve. Cuando el servidor la da por una casilla, aquí se ve sobre ella. */
	private float luz() {
		float vuelta = 2 * (this.p0.casillas() - 1), u = Math.max(0, this.van() / this.p0.paso() - .5F) % vuelta;
		return u <= this.p0.casillas() - 1 ? u : vuelta - u;
	}

	private void pulso(Pintor p, float x, float y, float w, float h) {
		float medio = x + w / 2, cada = (w - 36) / this.p0.casillas(), alto = Math.min(86, h * .28F), cy = y + h * .34F;
		// Tras pararla, se queda un momento donde estaba: verde, si era ahí; roja, si no.
		float si = destello(this.bien), no = destello(this.mal);
		boolean quieta = this.parada >= 0 && (this.espera() && this.pedido > 0 || si > 0 || no > 0);
		if (!quieta) {
			this.parada = -1;
		}
		float t = this.van();
		p.centrado("gruesa_18", quieta ? si > 0 ? "¡Bien!" : no > 0 ? "Ahí no era" : "…" : t < 0 ? "Atención…" : "Párala en la verde", medio, y + 40, w - 30, si > 0 ? VERDE : no > 0 ? CORAL : BLANCO);
		this.carril(p, x + 18, cy - alto / 2, cada, alto, this.p0.casillas(), quieta ? this.paradaZona : this.p0.zona(), quieta ? this.parada : this.luz(), quieta ? si > 0 ? 1 : no > 0 ? -1 : 0 : 0);
		float bw = Math.min(300, w - 60), bh = Math.min(96, y + h - 34 - (cy + alto / 2 + 22)), bx = medio - bw / 2, by = cy + alto / 2 + 22;
		boolean encima = this.zona(bx, by, bw, bh, this::parar);
		float hundida = Mth.clamp(1 - (Util.getMillis() - this.pulsado) / 220F, 0, 1);
		p.caja(bx - 5, by - 3, bw + 10, bh + 9, 18, 0xFF0A1116);
		p.caja(bx, by + 4, bw, bh, 15, 0xFF5C1018);
		p.caja(bx, by + 4 * hundida, bw, bh - 2, 15, ARGB.srgbLerp(.16F * (encima ? 1 : 0), 0xFFF0574E, BLANCO), 0xFFB3262A, false);
		p.caja(bx + 14, by + 4 * hundida + 1.5F, bw - 28, 1.5F, 0, 0x60FFFFFF);
		p.borde(bx, by + 4 * hundida, bw, bh - 2, 15, 1, encima ? 0xFFFFFFFF : 0xFFFF9C94);
		p.centrado("gruesa_26", "Parar", medio, by + bh / 2 + 8 + 4 * hundida, bw - 30, BLANCO);
		p.centrado("fina_12", "También con la barra espaciadora", medio, y + h - 12, w - 30, SUAVE);
	}

	/** El carril con la luz. @param como 1, si se ha parado en la zona; -1, si no; 0, mientras corre */
	private void carril(Pintor p, float x, float y, float cada, float alto, int casillas, int zona, float luz, int como) {
		p.caja(x - 6, y - 6, cada * casillas + 12, alto + 12, 12, 0xB0020A0E);
		p.borde(x - 6, y - 6, cada * casillas + 12, alto + 12, 12, 1, 0xFF2B6B74);
		for (int k = 0; k < casillas; k++) {
			boolean es = k == zona;
			float cx = x + k * cada + 2.5F, cw = cada - 5, cerca = Math.max(0, 1 - Math.abs(luz - k));
			if (es) {
				int halo = Math.round(alto * 1.7F);
				p.imagenDe("escena/brillo", cx + cw / 2 - halo / 2F, y + alto / 2 - halo / 2F, halo, halo, ARGB.color(Math.round(90 + 30 * Mth.sin(Util.getMillis() / 200F)), VERDE));
			}
			int arriba = es ? 0xFF58D67C : ARGB.srgbLerp(.5F * cerca, 0xFF1C4650, LUZ), abajo = es ? 0xFF1E7A40 : ARGB.srgbLerp(.4F * cerca, 0xFF102C34, LUZ);
			p.caja(cx, y, cw, alto, 7, arriba, abajo, false);
			p.borde(cx, y, cw, alto, 7, 1, es ? 0xFFC9FFD8 : 0xFF2F5F69);
		}
		float lx = x + (luz + .5F) * cada, ly = y + alto / 2;
		int color = como > 0 ? VERDE : como < 0 ? CORAL : 0xFFFFE9A8, halo = Math.round(alto * 1.9F), r = Math.round(Math.min(cada, alto) * .36F);
		p.imagenDe("escena/brillo", lx - halo / 2F, ly - halo / 2F, halo, halo, ARGB.color(230, color));
		p.caja(lx - r, ly - r, 2 * r, 2 * r, r, BLANCO, ARGB.srgbLerp(.35F, color, BLANCO), false);
		if (como != 0) {
			p.icono(como > 0 ? "hecho" : "cerrar", lx, ly, r + 4, como > 0 ? 0xFF125A2C : 0xFF8A1A1E);
		}
	}

	// ---- Los reflejos ----

	private void reflejos(Pintor p, float x, float y, float w, float h) {
		float medio = x + w / 2, arriba = y + 92, queda = Mth.clamp(1 - this.van() / Math.max(1, this.p0.paso()), 0, 1);
		p.centrado("gruesa_26", this.p0.pide(), medio, y + 42, w - 30, BLANCO);
		// Lo que hay para este botón.
		float bw = w - 60;
		int color = queda > .4F ? LUZ : queda > .2F ? ORO : CORAL;
		p.caja(x + 30, y + 62, bw, 9, 4.5F, 0xA0020A0E);
		if (queda > 0) {
			p.caja(x + 30, y + 62, Math.max(9, bw * queda), 9, 4.5F, color);
		}
		float sale = Mth.clamp((Util.getMillis() - this.salen) / SALE, 0, 1), e = 10, cw = (w - 3 * 14) / 2, ch = (y + h - 14 - arriba - e) / 2;
		for (int k = 0; k < 4 && k < this.p0.figuras().size(); k++) {
			int n = k;
			float bx = x + 14 + k % 2 * (cw + 14), by = arriba + k / 2 * (ch + e), menos = (1 - sale) * .12F;
			boolean encima = this.zona(bx, by, cw, ch, () -> this.pulsar(n));
			this.boton(p, bx + cw * menos / 2, by + ch * menos / 2, cw * (1 - menos), ch * (1 - menos), this.p0.colores().get(k), this.p0.figuras().get(k), encima, this.espera() && this.pedido > 0 && this.tecla == k ? 1 : 0);
		}
	}

	// ---- Las piezas ----

	/** Una figura con su luz. @param viva lo encendida que está, de 0 a 1 */
	private void figura(Pintor p, int color, float cx, float cy, float lado, float viva) {
		int[] c = COLORES[color];
		int halo = Math.round(lado * 2.3F), l = Math.round(lado);
		p.imagenDe("escena/brillo", cx - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(Math.round(190 * viva), c[0]));
		p.imagenDe(FORMAS[color], cx - lado / 2, cy - lado / 2, l, ARGB.srgbLerp(viva, ARGB.srgbLerp(.45F, c[2], c[1]), c[0]));
	}

	/** Una tecla de color con una figura encima. @param viva lo encendida que está, de 0 a 1 */
	private void boton(Pintor p, float x, float y, float w, float h, int color, int figura, boolean encima, float viva) {
		int[] c = COLORES[color];
		float s = Math.max(encima ? .22F : 0, .6F * viva), baja = 2.5F * viva;
		if (viva > 0 || encima) {
			int hw = Math.round(w * 1.5F), hh = Math.round(h * 1.7F);
			p.imagenDe("escena/brillo", x + w / 2 - hw / 2F, y + h / 2 - hh / 2F, hw, hh, ARGB.color(Math.round(80 * (encima ? 1 : 0) + 120 * viva), c[0]));
		}
		p.caja(x - 3, y - 2, w + 6, h + 6, 13, 0xFF0A1116);
		p.caja(x, y + 3, w, h - 1, 11, c[2]);
		p.caja(x, y + baja, w, h - 3, 11, ARGB.srgbLerp(s, ARGB.srgbLerp(.30F, c[1], c[0]), ARGB.srgbLerp(.3F, c[0], BLANCO)), ARGB.srgbLerp(s, c[1], c[0]), false);
		p.caja(x + 11, y + baja + 1.5F, w - 22, 1.2F, 0, 0x50FFFFFF);
		p.borde(x, y + baja, w, h - 3, 11, 1, ARGB.srgbLerp(encima ? 1 : 0, c[0], BLANCO));
		int lado = Math.round(Math.min(h * .62F, w * .5F));
		p.imagenDe(FORMAS[figura], x + w / 2 - lado / 2F, y + baja + h / 2 - lado / 2F + .5F, lado, c[2]);
		p.imagenDe(FORMAS[figura], x + w / 2 - lado / 2F, y + baja + h / 2 - lado / 2F - 2, lado, ARGB.srgbLerp(.82F, c[0], BLANCO));
	}

	// ---- Cómo acaba ----

	private void final_(Pintor p, float x, float y, float w, float h) {
		boolean gana = this.p0.que() == PirateoPayload.SUPERADA;
		float t = Mth.clamp((Util.getMillis() - this.fin) / 260F, 0, 1), u = t - 1, e = 1 + 2.3F * u * u * u + 1.3F * u * u, medio = x + w / 2, cy = y + h * .38F, r = 54 * e;
		int color = gana ? VERDE : CORAL, halo = Math.round(5.4F * r);
		p.imagenDe("escena/brillo", medio - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(130, color));
		p.caja(medio - r, cy - r, 2 * r, 2 * r, r, ARGB.srgbLerp(.3F, color, BLANCO), color, false);
		p.borde(medio - r, cy - r, 2 * r, 2 * r, r, 2, ARGB.srgbLerp(.6F, color, BLANCO));
		trazo(p, medio, cy, r, gana, Mth.clamp((Util.getMillis() - this.fin - 180) / 260F, 0, 1), gana ? 0xFF0C4424 : 0xFF5C1018);
		p.centrado("gruesa_26", this.p0.nombre(), medio, y + h * .38F + 54 + 48, w - 30, BLANCO);
		if (!this.p0.textos().isEmpty()) {
			List<String> l = p.partir("fina_14", this.p0.textos().getFirst(), w - 80, 3);
			for (int k = 0; k < l.size(); k++) {
				p.centrado("fina_14", l.get(k), medio, y + h * .38F + 54 + 74 + 19 * k, w - 60, 0xFFE4F6F7);
			}
		}
	}

	/** Un visto bueno o una equis dentro de un círculo de ese radio, que se va trazando. @param t cuánto lleva trazado, de 0 a 1 */
	private static void trazo(Pintor p, float cx, float cy, float r, boolean bien, float t, int color) {
		float uno = Mth.clamp(t * 2.6F, 0, 1), dos = Mth.clamp((t - .38F) / .62F, 0, 1);
		if (bien) {
			barra(p, cx - .44F * r, cy + .02F * r, cx - .13F * r, cy + .33F * r, r, uno, color);
			barra(p, cx - .13F * r, cy + .33F * r, cx + .45F * r, cy - .29F * r, r, dos, color);
		} else {
			barra(p, cx - .35F * r, cy - .35F * r, cx + .35F * r, cy + .35F * r, r, uno, color);
			barra(p, cx + .35F * r, cy - .35F * r, cx - .35F * r, cy + .35F * r, r, dos, color);
		}
	}

	private static void barra(Pintor p, float x0, float y0, float x1, float y1, float r, float t, int color) {
		if (t > 0) {
			float dx = x1 - x0, dy = y1 - y0, largo = Mth.sqrt(dx * dx + dy * dy) * t, grueso = .19F * r;
			p.girar(x0, y0, 1, (float) Math.atan2(dy, dx));
			p.caja(-grueso / 2, -grueso / 2, largo + grueso, grueso, grueso / 2, color);
			p.soltar();
		}
	}
}
