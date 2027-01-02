package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.juego.Tapete;
import gg.calvos.craft.red.RuletaClic;
import gg.calvos.craft.red.RuletaPayload;
import gg.calvos.craft.red.RuletaPayload.Alguien;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * La ruleta del Casino con el modpack: el tapete clásico, con las apuestas que van en las líneas, y la rueda girando a la vista.
 * Aquí solo se colocan las fichas: se pagan al pulsar «Apostar», y lo que pasa en la mesa lo cuenta el servidor (juego/VentanaRuleta.java). La rueda y las fichas las dibuja herramientas/generar_ruleta.py.
 */
public final class RuletaPropia extends Screen {
	static final int[] FICHAS = {10, 25, 50, 100};
	/** Las cajas de debajo de las docenas, de izquierda a derecha, y lo que se lee en ellas. */
	private static final int[] GRUPOS = {Tapete.BAJOS, Tapete.PAR, Tapete.ROJO, Tapete.NEGRO, Tapete.IMPAR, Tapete.ALTOS};
	private static final String[] ROTULOS = {"1 a 18", "Par", "Rojo", "Negro", "Impar", "19 a 36"};

	/** Lo que mide la ventana con las casillas a su tamaño. Si no cabe, se estrechan, y si sigue sin caber, se reduce entera. */
	private static final int ANCHO = 904, ALTO = 500, CABECERA = 54, COLUMNA = 42, FILA = 54, GRUPO = 50, MENOS = 6, IZQUIERDA = 274, CERO = 44, DOS_A_UNO = 46, RUEDA = 238;
	/** Hasta dónde llega, a cada lado de una línea, la apuesta que va en ella: en partes de una casilla, a lo ancho y a lo alto. */
	private static final float LINEA = .25F, RENGLON = .2F;

	private static final int ROJO = 0xFFC82430, NEGRO = 0xFF24222C, VERDE = 0xFF188A4E, PANO = 0xFF145C3E, APAGADA = 0xFF0E3424;
	private static final int BLANCO = 0xFFFFFFFF, CREMA = 0xFFF6EFE2, SUAVE = 0xFFD9BEB4, HILO = 0xFFECBE60, ORO = 0xFFFFD66E, TENUE = 0xFF96A89C, TINTA = 0xFF3E2608;

	/** Los tics que hay para apostar (MesaRuleta) y los de la bola y el plato, sus vueltas y cómo frenan (MesasCasino.Plato). */
	private static final float ESPERA = 400, CAE = 120, GIRO = 150, VUELTAS = 2, VUELTAS_BOLA = 9, FRENA = 1.7F, FRENA_BOLA = 2.1F;
	/** Por dónde corre la bola y dónde queda, en partes del radio; lo que gira la rueda sola, en grados por segundo, y lo que hay de un número a otro. */
	private static final float FUERA = .872F, DENTRO = .47F, REPOSO = 7, PASO = 360F / Tapete.ORDEN.size();

	private record Zona(float x, float y, float w, float h, Runnable que) {
	}

	private RuletaPayload mesa;
	private long llega = Util.getMillis(), antes = this.llega;
	/** Lo que se está colocando y aún no se ha pagado, y cómo estaba antes de cada cambio. */
	private int[] pone = new int[Tapete.CASILLAS];
	private final Deque<int[]> deshacer = new ArrayDeque<>();
	/** Cuándo se puso la última ficha de cada casilla: cae desde un poco más arriba. */
	private final long[] cae = new long[Tapete.CASILLAS];
	private static int elegida;
	private String aviso = "";
	private long avisado;
	/** Ya se está apostando para la siguiente: el resultado deja de ocupar el tapete. */
	private boolean sigue;
	private boolean espera;
	private float giro, salida, velocidad = REPOSO;

	private final List<Zona> zonas = new ArrayList<>();
	private float unidad = 1, tamano = 1, x0, y0, ratonX, ratonY;
	private int cw, ch, cg, w, h;
	private float tx, ty, nx, ny;
	private boolean mano;

	private RuletaPropia(RuletaPayload mesa) {
		super(Component.literal("Ruleta"));
		this.mesa = mesa;
	}

	// ---- Lo que cuenta el servidor ----

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(RuletaPayload.TYPE, RuletaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RuletaClic.TYPE, RuletaClic.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(RuletaPayload.TYPE, (m, contexto) -> recibir(m));
	}

	private static void recibir(RuletaPayload m) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof RuletaPropia r) {
			// Si llega dos veces que se abra, sigue la que hay: al cambiarla por otra, se le diría al servidor que se ha cerrado.
			if (m.que() == RuletaPayload.CIERRA) {
				r.onClose();
			} else {
				r.poner(m);
			}
		} else if (m.que() == RuletaPayload.ABRE) {
			mc.gui.setScreen(new RuletaPropia(m));
		}
	}

	private void poner(RuletaPayload m) {
		if (m.fase() == RuletaPayload.GIRA && this.mesa.fase() != RuletaPayload.GIRA) {
			this.salida = this.giro;
		}
		if (m.fase() != this.mesa.fase()) {
			this.sigue = false;
		}
		this.mesa = m;
		this.llega = Util.getMillis();
		if (m.que() == RuletaPayload.HECHO) {
			this.pone = new int[Tapete.CASILLAS];
			this.deshacer.clear();
			this.espera = false;
		}
		if (!m.aviso().isEmpty()) {
			this.avisar(m.aviso());
			this.espera = false;
		}
	}

	private void avisar(String que) {
		this.aviso = que;
		this.avisado = Util.getMillis();
	}

	/** Los tics de la fase en este instante: los que quedan para apostar o los que han pasado. */
	private float tics() {
		float van = (Util.getMillis() - this.llega) / 50F;
		return this.mesa.fase() == RuletaPayload.APUESTAS ? Math.max(0, this.mesa.tics() - van) : this.mesa.tics() + van;
	}

	private boolean resultado() {
		return this.mesa.fase() == RuletaPayload.RESULTADO && !this.sigue;
	}

	@Override
	public void removed() {
		if (ClientPlayNetworking.canSend(RuletaClic.TYPE)) {
			ClientPlayNetworking.send(new RuletaClic(null));
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ---- Lo que se hace ----

	private void cambiar(int[] otras) {
		this.deshacer.push(this.pone);
		this.pone = otras;
		this.aviso = "";
		this.sigue = true;
	}

	private void sonar(float tono) {
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_PLACE, tono, .5F));
	}

	private void ficha(int casilla) {
		int cabe = Tapete.POR_CASILLA - this.mesa.puestas()[casilla] * (this.cuenta() ? 1 : 0) - this.pone[casilla];
		int queda = Tapete.POR_TIRADA - this.pagado() - Tapete.suma(this.pone), mas = Math.min(FICHAS[elegida], cabe);
		if (mas <= 0) {
			this.avisar("Como máximo, ¤" + Tapete.POR_CASILLA + " en cada casilla.");
		} else if (mas > queda) {
			this.avisar("Como máximo, ¤" + Tapete.POR_TIRADA + " en cada tirada.");
		} else {
			int[] otras = this.pone.clone();
			otras[casilla] += mas;
			this.cambiar(otras);
			this.cae[casilla] = Util.getMillis();
			this.sonar(1.1F);
		}
	}

	private void quitar(int casilla) {
		if (this.pone[casilla] > 0) {
			int[] otras = this.pone.clone();
			otras[casilla] = 0;
			this.cambiar(otras);
			this.sonar(.8F);
		}
	}

	private void volver() {
		if (!this.deshacer.isEmpty()) {
			this.pone = this.deshacer.pop();
			this.aviso = "";
		}
	}

	private void borrar() {
		this.cambiar(new int[Tapete.CASILLAS]);
	}

	private void repetir() {
		this.cambiar(this.mesa.ultimas().clone());
		for (int c = 0; c < Tapete.CASILLAS; c++) {
			this.cae[c] = this.pone[c] > 0 ? Util.getMillis() : 0;
		}
		this.sonar(1);
	}

	private void doblar() {
		int[] otras = this.pone.clone();
		for (int c = 0; c < Tapete.CASILLAS; c++) {
			otras[c] *= 2;
			if (otras[c] > Tapete.POR_CASILLA) {
				this.avisar("Al doblar, pasarías de ¤" + Tapete.POR_CASILLA + " en una casilla.");
				return;
			}
		}
		if (Tapete.suma(otras) + this.pagado() > Tapete.POR_TIRADA) {
			this.avisar("Al doblar, pasarías de ¤" + Tapete.POR_TIRADA + " en esta tirada.");
			return;
		}
		this.cambiar(otras);
		this.sonar(1);
	}

	/** Las fichas que ya están pagadas cuentan hasta que se ve el resultado. */
	private boolean cuenta() {
		return this.mesa.fase() != RuletaPayload.RESULTADO;
	}

	private int pagado() {
		return this.cuenta() ? Tapete.suma(this.mesa.puestas()) : 0;
	}

	/** Las paga. Sin ninguna puesta, las mismas de la última vez. */
	private void apostar() {
		int[] que = Tapete.suma(this.pone) > 0 ? this.pone : this.mesa.ultimas();
		if (!this.espera && this.mesa.fase() != RuletaPayload.GIRA && Tapete.suma(que) > 0) {
			this.espera = true;
			this.aviso = "";
			ClientPlayNetworking.send(new RuletaClic(que));
		}
	}

	/** La casilla en la que caería una ficha ahí, o -1. Cerca de una línea, la que va entre los números. */
	private int casilla(float x, float y) {
		float u = (x - this.nx) / this.cw, v = (y - this.ny) / this.ch;
		if (v < 0 || u < -CERO / (float) this.cw || u >= 12 + DOS_A_UNO / (float) this.cw) {
			return -1;
		}
		float docenas = this.ny + 3 * this.ch + 6, grupos = docenas + this.cg;
		if (y >= docenas) {
			return u < 0 || u >= 12 || y >= grupos + this.cg ? -1 : y < grupos ? Tapete.DOCENA + (int) (u / 4) : GRUPOS[(int) (u / 2)];
		}
		if (u >= 12) {
			return Tapete.en(25, 2 * Math.min(2, (int) v) + 1);
		}
		if (u < -LINEA) {
			return 0;
		}
		int columna = Math.round(u), fila = Math.round(v);
		return Tapete.en(Math.abs(u - columna) < LINEA && columna < 12 ? 2 * columna : 2 * Mth.clamp((int) u, 0, 11) + 1, Math.abs(v - fila) < RENGLON && fila > 0 ? 2 * fila : 2 * Math.min(2, (int) v) + 1);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		float x = ((float) e.x() / this.unidad - this.x0) / this.tamano, y = ((float) e.y() / this.unidad - this.y0) / this.tamano;
		int c = this.casilla(x, y);
		if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT && c >= 0) {
			this.quitar(c);
		} else if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (c >= 0) {
				this.ficha(c);
				return true;
			}
			for (Zona q : this.zonas) {
				if (x >= q.x && x < q.x + q.w && y >= q.y && y < q.y + q.h) {
					AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
					q.que.run();
					return true;
				}
			}
			if (x < 0 || y < 0 || x > this.w || y > this.h) {
				this.onClose();
			}
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		int ficha = e.key() - InputConstants.KEY_1;
		if (ficha >= 0 && ficha < FICHAS.length) {
			elegida = ficha;
		} else if (e.key() == InputConstants.KEY_BACKSPACE || e.key() == InputConstants.KEY_Z) {
			this.volver();
		} else if (Campo.intro(e)) {
			this.apostar();
		} else {
			return super.keyPressed(e);
		}
		return true;
	}

	// ---- El dibujo ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
		this.extractBlurredBackground(g);
	}

	/** El centro de un texto, a lo ancho y a lo alto. */
	static void centro(Pintor p, String letra, String t, float x, float y, int color) {
		p.texto(letra, t, x - p.mide(letra, t) / 2F, medio(letra, y), color);
	}

	/** La línea en la que se apoya un texto para quedar centrado en esa altura. */
	static float medio(String letra, float y) {
		return y + .355F * Integer.parseInt(letra.substring(letra.indexOf('_') + 1));
	}

	private boolean dentro(float x, float y, float w, float h) {
		return this.ratonX >= x && this.ratonX < x + w && this.ratonY >= y && this.ratonY < y + h;
	}

	private boolean zona(float x, float y, float w, float h, Runnable que) {
		this.zonas.add(new Zona(x, y, w, h, que));
		boolean encima = this.dentro(x, y, w, h);
		this.mano |= encima;
		return encima;
	}

	private static int claro(int color, float cuanto) {
		return ARGB.srgbLerp(cuanto, color, BLANCO);
	}

	private static int oscuro(int color, float cuanto) {
		return ARGB.srgbLerp(cuanto, color, 0xFF000000);
	}

	private static int color(int n) {
		return n == 0 ? VERDE : Tapete.ROJOS.contains(n) ? ROJO : NEGRO;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		Pintor p = new Pintor(g);
		this.unidad = p.unidad();
		int falta = ANCHO - (p.ancho - 16), baja = ALTO - (p.alto - 8);
		this.cw = COLUMNA - Mth.clamp(Math.ceilDiv(falta, 12), 0, MENOS);
		int menos = Mth.clamp(Math.ceilDiv(baja, 5), 0, MENOS);
		this.ch = FILA - menos;
		this.cg = GRUPO - menos;
		this.w = ANCHO - 12 * (COLUMNA - this.cw);
		this.h = ALTO - 5 * menos;
		this.tamano = Math.min(1, Math.min((p.ancho - 8F) / this.w, (p.alto - 6F) / this.h));
		this.x0 = p.encajar((p.ancho - this.w * this.tamano) / 2);
		this.y0 = p.encajar((p.alto - this.h * this.tamano) / 2);
		this.ratonX = (raton / this.unidad - this.x0) / this.tamano;
		this.ratonY = (altura / this.unidad - this.y0) / this.tamano;
		this.zonas.clear();
		this.mano = false;
		VentanaPropia.tintar(Tinte.ROJO);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		p.girar(this.x0, this.y0, this.tamano, 0);
		VentanaPropia.marco(p, 0, 0, this.w, this.h);
		this.cabecera(p);
		this.tx = IZQUIERDA;
		this.ty = CABECERA + 14;
		this.nx = this.tx + 10 + CERO;
		this.ny = this.ty + 8;
		int c = this.casilla(this.ratonX, this.ratonY);
		this.mano |= c >= 0;
		this.rueda(p, 5 * menos);
		this.tapete(p, c);
		this.renglon(p, c);
		this.ordenes(p);
		p.soltar();
		p.fin();
		if (this.mano) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	private void cabecera(Pintor p) {
		VentanaPropia.cabecera(p, 0, 0, this.w, CABECERA, "feria_c", 420, CABECERA);
		VentanaPropia.bajoCabecera(p, 0, CABECERA, this.w);
		p.figura("ruleta", 10, -8, 64);
		p.texto("gruesa_21", "Ruleta", 84, medio("gruesa_21", 20), BLANCO);
		p.texto("fina_12", this.mesa.crupier() + ": «" + this.mesa.frase() + "»", 85, medio("fina_12", 39), VentanaPropia.ACOMPANA);
		float mide = Monedas.todo(this.mesa.saldo(), 15) + 24;
		p.caja(this.w - 50 - mide, 13, mide, 28, 14, 0xD8240A14);
		Monedas.pintar(p, this.mesa.saldo(), this.w - 62, 34.5F, 15, 0);
		MapaPropio.cerrar(p, this.w - 41, 13, this.zona(this.w - 41, 13, 28, 28, this::onClose));
	}

	// ---- La rueda, los últimos números y quién juega ----

	private static float vueltas(float u) {
		return VUELTAS * 360 * (1 - (float) Math.pow(1 - u, FRENA));
	}

	private void rueda(Pintor p, int menos) {
		long ahora = Util.getMillis();
		float pasa = Math.min(.1F, (ahora - this.antes) / 1000F), lado = RUEDA - menos, r = lado / 2, x = 20 + RUEDA / 2F, y = CABECERA + 15 + r;
		this.antes = ahora;
		int fase = this.mesa.fase();
		boolean gira = fase == RuletaPayload.GIRA;
		float u = gira ? Math.min(1, this.tics() / GIRO) : 1;
		if (gira) {
			this.giro = this.salida + vueltas(u);
			this.velocidad = 0;
		} else if (fase != RuletaPayload.RESULTADO) {
			this.velocidad = Math.min(REPOSO, this.velocidad + REPOSO * pasa);
			this.giro += this.velocidad * pasa;
		}
		this.giro %= 360 * 40;
		p.imagenDe("escena/brillo", x - r * 1.2F, y - r * 1.12F, Math.round(lado * 1.2F), Math.round(lado * 1.2F), 0xC0000000);
		this.capa(p, "vaso", x, y, lado, 0, BLANCO);
		this.capa(p, "plato", x, y, lado, this.giro, BLANCO);
		this.capa(p, "luz", x, y, lado, 0, BLANCO);
		int ultimo = gira || fase == RuletaPayload.RESULTADO ? this.mesa.numero() : this.mesa.salidos().isEmpty() ? -1 : this.mesa.salidos().getFirst();
		if (ultimo >= 0) {
			float hueco = this.giro + PASO * Tapete.ORDEN.indexOf(ultimo), b = gira ? Math.min(1, u * GIRO / CAE) : 1;
			float caida = Mth.clamp((b - .7F) / .3F, 0, 1), bote = (float) Math.abs(Math.cos(caida * Math.PI * 2.5)) * (1 - caida);
			if (this.resultado()) {
				this.capa(p, "gana", x, y, lado, hueco, ARGB.color(190 + Math.round(65 * (float) Math.sin(ahora / 180.0)), BLANCO));
			}
			this.bola(p, x, y, r, hueco, b, b < .7F ? FUERA : DENTRO + (FUERA - DENTRO) * bote * .9F);
		}
		if (this.resultado()) {
			// El número, en el centro: crece al salir.
			float crece = Math.min(1, this.tics() / 4), k = crece * (1.7F - .7F * crece);
			p.girar(x, y, k, 0);
			p.caja(-41, -38, 82, 82, 41, 0x70000000);
			p.caja(-39, -39, 78, 78, 39, HILO);
			int c = color(this.mesa.numero());
			p.caja(-36.5F, -36.5F, 73, 73, 36.5F, claro(c, .18F), oscuro(c, .1F), false);
			boolean cero = this.mesa.numero() == 0;
			centro(p, "gruesa_38", String.valueOf(this.mesa.numero()), 0, cero ? 0 : -5, BLANCO);
			if (!cero) {
				centro(p, "gruesa_10", Tapete.ROJOS.contains(this.mesa.numero()) ? "Rojo" : "Negro", 0, 20, CREMA);
			}
			p.soltar();
		}
		float quedan = this.tics();
		if (fase == RuletaPayload.APUESTAS) {
			anillo(p, x, y, r + 5, 1, 0x60000000);
			anillo(p, x, y, r + 5, quedan / ESPERA, ORO);
		}
		y += r + 18;
		VentanaPropia.hueco(p, 20, y, RUEDA, 32);
		int s = (int) Math.ceil(quedan / 20);
		String dice = gira ? "No va más" : fase == RuletaPayload.APUESTAS ? "La bola sale en " : fase == RuletaPayload.RESULTADO ? "Ya puedes volver a apostar" : "La bola sale al apostar", cifra = fase == RuletaPayload.APUESTAS ? s + " s" : "";
		float ancho = p.mide("fina_14", dice) + p.mide("gruesa_15", cifra), dx = x - ancho / 2;
		p.texto("gruesa_15", cifra, dx + p.texto("fina_14", dice, dx, medio("fina_14", y + 16), CREMA), medio("fina_14", y + 16), ORO);
		y += 44;
		p.texto("gruesa_10", "Últimos números", 22, y + 9, SUAVE);
		if (this.mesa.salidos().isEmpty()) {
			p.texto("fina_12", "Aquí verás los que vayan saliendo", 22, y + 32, TENUE);
		}
		for (int i = 0; i < this.mesa.salidos().size(); i++) {
			int n = this.mesa.salidos().get(i);
			float cx = 20 + 30.2F * i;
			if (i == 0) {
				p.caja(cx - 1.5F, y + 16.5F, 29.6F, 29, 8, HILO);
			}
			p.caja(cx, y + 18, 26.6F, 26, 7, claro(color(n), .16F), color(n), false);
			centro(p, "gruesa_13", String.valueOf(n), cx + 13.3F, y + 31, BLANCO);
		}
		y += 52;
		p.texto("gruesa_10", "En la mesa", 22, y + 9, SUAVE);
		this.jugadores(p, 20, y + 16);
	}

	private void capa(Pintor p, String cual, float x, float y, float lado, float grados, int color) {
		p.girar(x, y, lado / RUEDA, (float) Math.toRadians(grados));
		p.imagenDe("ruleta/" + cual, -RUEDA / 2F, -RUEDA / 2F, RUEDA, color);
		p.soltar();
	}

	/** Va al revés que la rueda, cada vez más despacio. @param b de 0 a 1, lo que lleva de camino */
	private void bola(Pintor p, float x, float y, float r, float hueco, float b, float lejos) {
		float grados = hueco + VUELTAS_BOLA * 360 * (float) Math.pow(1 - b, FRENA_BOLA), d = r * .1F;
		if (b < .7F) {
			// La estela: por donde acaba de pasar.
			int n = 9;
			float[] ex = new float[n], ey = new float[n], grueso = new float[n];
			int[] color = new int[n];
			for (int i = 0; i < n; i++) {
				double a = Math.toRadians(grados + i * 5 * (1 - b));
				ex[i] = x + r * lejos * (float) Math.sin(a);
				ey[i] = y - r * lejos * (float) Math.cos(a);
				grueso[i] = d * .8F * (1 - i / (float) n);
				color[i] = ARGB.color(90 - 10 * i, BLANCO);
			}
			p.cinta(ex, ey, grueso, color, n);
		}
		double a = Math.toRadians(grados);
		float bx = x + r * lejos * (float) Math.sin(a), by = y - r * lejos * (float) Math.cos(a);
		p.caja(bx - d / 2 + 1, by - d / 2 + 2, d, d, d / 2, 0x60000000);
		p.girar(bx, by, d / 16, 0);
		p.imagenDe("ruleta/bola", -8, -8, 16, BLANCO);
		p.soltar();
	}

	/** Un trozo de circunferencia, desde arriba y en el sentido de las agujas del reloj. */
	static void anillo(Pintor p, float x, float y, float r, float cuanto, int color) {
		int n = 2 + Math.round(70 * cuanto);
		float[] ax = new float[n], ay = new float[n], grueso = new float[n];
		int[] colores = new int[n];
		for (int i = 0; i < n; i++) {
			double a = Math.TAU * cuanto * i / (n - 1);
			ax[i] = x + r * (float) Math.sin(a);
			ay[i] = y - r * (float) Math.cos(a);
			grueso[i] = 3.5F;
			colores[i] = color;
		}
		p.cinta(ax, ay, grueso, colores, n);
	}

	/** Hasta tres, con su nombre; si son más, solo sus caras. */
	private void jugadores(Pintor p, float x, float y) {
		List<Alguien> quienes = this.mesa.mesa();
		if (quienes.isEmpty()) {
			p.texto("fina_12", "Todavía no ha apostado nadie", x + 2, y + 16, TENUE);
			return;
		}
		boolean nombres = quienes.size() <= 3, sale = this.mesa.fase() == RuletaPayload.RESULTADO;
		int caben = nombres ? Math.max(2, quienes.size()) : Math.max(5, Math.min(6, quienes.size()));
		float cada = (RUEDA + 4F) / caben, ancho = cada - 4;
		for (int i = 0; i < Math.min(caben, quienes.size()); i++) {
			Alguien q = quienes.get(i);
			float cx = x + cada * i;
			p.caja(cx, y, ancho, 44, 8, 0x50000000);
			var conexion = this.minecraft.getConnection();
			var info = conexion == null ? null : conexion.getPlayerInfo(q.id());
			p.cara((info != null ? info.getSkin() : DefaultPlayerSkin.get(q.id())).body().texturePath(), info == null || info.showHat(), nombres ? cx + 6 : cx + (ancho - 20) / 2, y + 5, 20, 0, 0);
			if (nombres) {
				boolean yo = this.minecraft.player != null && q.id().equals(this.minecraft.player.getUUID());
				p.desde("gruesa_10", yo ? "Tú" : q.nombre(), cx + 30, medio("gruesa_10", y + 15), ancho - 34, CREMA);
			}
			centro(p, "gruesa_10", sale ? q.recibe() > 0 ? "+¤" + q.recibe() : "Nada" : "¤" + q.pone(), cx + ancho / 2, y + 35, sale && q.recibe() == 0 ? TENUE : ORO);
		}
	}

	// ---- El tapete ----

	/** Lo que se lee en una casilla cede el sitio a su ficha. */
	private int hay(int c) {
		return this.pone[c] + (this.mesa.fase() != RuletaPayload.RESULTADO || this.resultado() ? this.mesa.puestas()[c] : 0);
	}

	private void tapete(Pintor p, int sobre) {
		float tw = this.w - this.tx - 12, th = 3 * this.ch + 2 * this.cg + 28;
		p.caja(this.tx, this.ty, tw, th, 12, HILO);
		p.caja(this.tx + 1.5F, this.ty + 1.5F, tw - 3, th - 3, 11, 0xFF18704A, 0xFF0C4630, false);
		boolean sale = this.resultado();
		int numero = sale ? this.mesa.numero() : -1;
		List<Integer> cubre = sobre < 0 ? List.of() : Tapete.numeros(sobre);
		this.casilla(p, 0, "0", "gruesa_21", this.nx - CERO, this.ny, CERO, 3 * this.ch, VERDE, cubre.contains(0), numero, sobre);
		for (int n = 1; n <= 36; n++) {
			this.casilla(p, n, String.valueOf(n), "gruesa_18", this.nx + this.cw * (Tapete.x(n) - 1) / 2F, this.ny + this.ch * (Tapete.y(n) - 1) / 2F, this.cw, this.ch, color(n), cubre.contains(n), numero, sobre);
		}
		for (int i = 0; i < 3; i++) {
			int c = Tapete.FILA + i;
			this.casilla(p, c, "2 a 1", "gruesa_13", this.nx + 12 * this.cw, this.ny + this.ch * (Tapete.y(c) - 1) / 2F, DOS_A_UNO, this.ch, PANO, false, numero, sobre);
			this.casilla(p, Tapete.DOCENA + i, Tapete.nombre(Tapete.DOCENA + i), "gruesa_15", this.nx + 4 * this.cw * i, this.ny + 3 * this.ch + 6, 4 * this.cw, this.cg, PANO, false, numero, sobre);
		}
		for (int i = 0; i < GRUPOS.length; i++) {
			int c = GRUPOS[i];
			this.casilla(p, c, ROTULOS[i], "gruesa_15", this.nx + 2 * this.cw * i, this.ny + 3 * this.ch + 6 + this.cg, 2 * this.cw, this.cg, c == Tapete.ROJO ? ROJO : c == Tapete.NEGRO ? NEGRO : PANO, false, numero, sobre);
		}
		for (int c = 0; c < Tapete.CASILLAS; c++) {
			if (this.hay(c) > 0) {
				this.ficha(p, c, sale);
			}
		}
		if (sobre >= 0 && this.pone[sobre] == 0 && this.hay(sobre) == 0) {
			float[] q = this.sitio(sobre);
			p.alfa = .7F;
			ficha(p, q[0], q[1], 25, FICHAS[elegida], FICHAS[elegida]);
			p.alfa = 1;
		}
		for (int c = 0; sale && c < Tapete.CASILLAS; c++) {
			int recibe = Tapete.numeros(c).contains(numero) ? this.mesa.puestas()[c] * Tapete.paga(c) : 0;
			if (recibe > 0) {
				this.premio(p, c, recibe);
			}
		}
	}

	/** @param cubierta si la cubre la apuesta en la que está el ratón @param numero el que ha salido, o -1 */
	private void casilla(Pintor p, int c, String rotulo, String letra, float x, float y, float w, float h, int color, boolean cubierta, int numero, int sobre) {
		boolean gana = numero >= 0 && (c == numero || this.mesa.puestas()[c] > 0 && Tapete.numeros(c).contains(numero)), apagada = numero >= 0 && !gana, encima = cubierta || c == sobre;
		boolean lisa = c < Tapete.DOCENA || c == Tapete.ROJO || c == Tapete.NEGRO;
		x += 2;
		y += 2;
		w -= 4;
		h -= 4;
		int arriba = claro(color, .14F), abajo = oscuro(color, .07F);
		if (apagada) {
			arriba = abajo = ARGB.srgbLerp(.58F, color, APAGADA);
		} else if (encima) {
			arriba = color == ROJO ? 0xFFFF4A54 : claro(color, .32F);
			abajo = color == ROJO ? 0xFFE22C3A : claro(color, .2F);
		}
		if (gana) {
			float late = .75F + .25F * (float) Math.sin(Util.getMillis() / 180.0);
			for (int i = 3; i > 0; i--) {
				p.caja(x - 2 * i, y - 2 * i, w + 4 * i, h + 4 * i, 7 + 2 * i, ARGB.color(Math.round(48 * late), 0xFFCE5A));
			}
		}
		p.caja(x, y, w, h, 7, arriba, abajo, false);
		if (gana || encima || !lisa) {
			p.borde(x, y, w, h, 7, gana ? 2 : encima ? 1.5F : 1, gana ? 0xFFFFD668 : encima ? BLANCO : ARGB.srgbLerp(apagada ? .6F : .35F, HILO, PANO));
		}
		int tinta = apagada ? TENUE : BLANCO;
		if (this.hay(c) == 0 && c != sobre || c == 0 || c >= Tapete.DOCENA && c < Tapete.PAR) {
			centro(p, letra, rotulo, x + w / 2, y + h / 2, tinta);
		} else {
			centro(p, letra.equals("gruesa_18") ? "gruesa_15" : "gruesa_13", rotulo, x + w / 2, y + 11, tinta);
		}
	}

	/** Dónde queda el centro de la ficha: en su línea, o debajo del nombre de la casilla. */
	private float[] sitio(int c) {
		float x = this.nx + this.cw * Tapete.x(c) / 2F, y = this.ny + this.ch * Tapete.y(c) / 2F;
		if (c == 0) {
			return new float[] {this.nx - CERO / 2F, y + 28};
		}
		if (c < Tapete.DOCENA) {
			return new float[] {x, y + this.ch * .17F};
		}
		if (c >= Tapete.ENTRE) {
			return new float[] {x, y};
		}
		if (c >= Tapete.FILA) {
			return new float[] {this.nx + 12 * this.cw + DOS_A_UNO / 2F, y + this.ch * .17F};
		}
		float fila = this.ny + 3 * this.ch + 6 + this.cg / 2F;
		return c < Tapete.PAR ? new float[] {x + 1.55F * this.cw, fila} : new float[] {x, fila + this.cg * 1.17F};
	}

	private void ficha(Pintor p, int c, boolean sale) {
		float[] q = this.sitio(c);
		boolean gana = sale && Tapete.numeros(c).contains(this.mesa.numero()), pagada = this.pone[c] == 0;
		float cae = 1 - Mth.clamp((Util.getMillis() - this.cae[c]) / 130F, 0, 1);
		p.alfa = sale && !gana && pagada ? .35F : 1 - .4F * cae;
		float lado = 25 * (1 + .5F * cae);
		ficha(p, q[0], q[1] - 8 * cae, lado, this.hay(c), 0);
		if (pagada && !sale) {
			p.borde(q[0] - lado / 2 - .5F, q[1] - lado * .54F - .5F, lado + 1, lado + 1, lado / 2, 1.5F, ORO);
		}
		p.alfa = 1;
	}

	/** Una ficha, o unas cuantas si hacen falta varias para esa cantidad. @param sola la única que se dibuja, o 0 para las que hagan falta */
	static void ficha(Pintor p, float x, float y, float lado, int cuanto, int sola) {
		int debajo = 0, mayor = 0, queda = cuanto;
		for (int i = FICHAS.length - 1; i >= 0 && sola == 0; i--) {
			if (queda >= FICHAS[i]) {
				mayor = Math.max(mayor, FICHAS[i]);
				debajo += queda / FICHAS[i];
				queda %= FICHAS[i];
			}
		}
		mayor = sola > 0 ? sola : Math.max(mayor, FICHAS[0]);
		debajo = Mth.clamp(debajo - 1, 0, 3);
		p.caja(x - lado * .5F + 1, y - lado * .36F, lado, lado, lado / 2, 0x50000000);
		for (int i = debajo; i >= 0; i--) {
			p.girar(x, y - (debajo - i) * lado * .1F, lado / 32, 0);
			p.imagenDe("ruleta/ficha_" + mayor, -16, -16, 32, BLANCO);
			p.soltar();
		}
		String t = String.valueOf(cuanto), letra = lado > 30 ? t.length() > 2 ? "gruesa_13" : "gruesa_15" : t.length() > 2 ? "gruesa_8" : "gruesa_10";
		centro(p, letra, t, x, y - lado * .04F - debajo * lado * .1F, mayor == 100 ? TINTA : mayor == 50 ? 0xFF8E1F26 : mayor == 25 ? 0xFF1B6A3A : 0xFF1F448E);
	}

	/** Lo que se recibe por esa casilla, encima de ella. */
	private void premio(Pintor p, int c, int recibe) {
		float[] q = this.sitio(c);
		String t = "+¤" + recibe;
		float ancho = p.mide("gruesa_13", t) + 18, sale = Mth.clamp(this.tics() / 5 - .6F, 0, 1), y = q[1] - 32 - 5 * (1 - sale) - (c < Tapete.DOCENA ? 14 : 0), x = Mth.clamp(q[0] - ancho / 2, this.tx + 4, this.w - 16 - ancho);
		p.alfa = sale;
		p.caja(x + 1, y + 2, ancho, 21, 10.5F, 0x60000000);
		p.caja(x, y, ancho, 21, 10.5F, 0xFFFFE48C, 0xFFF2B03A, false);
		p.texto("gruesa_13", t, x + 9, medio("gruesa_13", y + 10.5F), TINTA);
		p.alfa = 1;
	}

	// ---- Debajo del tapete ----

	/** Lo que cubre la casilla en la que está el ratón y lo que se recibiría; si no hay ninguna, cómo va la tirada. */
	private void renglon(Pintor p, int c) {
		float x = this.tx, y = this.ty + 3 * this.ch + 2 * this.cg + 36, w = this.w - this.tx - 12, m = y + 16;
		VentanaPropia.hueco(p, x, y, w, 32);
		int fase = this.mesa.fase(), total = Tapete.suma(this.pone), pagado = Tapete.suma(this.mesa.puestas());
		String dice, derecha = "";
		int color = CREMA;
		if (!this.aviso.isEmpty() && Util.getMillis() - this.avisado < 5000) {
			dice = this.aviso;
			color = 0xFFFF9C94;
		} else if (c >= 0) {
			List<Integer> n = Tapete.numeros(c);
			int cuanto = this.hay(c) > 0 && !this.resultado() ? this.hay(c) : FICHAS[elegida];
			String nombre = c >= Tapete.ENTRE ? Tapete.nombre(c).split("[ ,]")[0] : Tapete.nombre(c);
			boolean sueltos = n.size() > 1 && n.size() <= 6;
			float dx = x + 16 + p.texto("gruesa_15", nombre.equals("Seis") ? "Seis números" : nombre, x + 16, medio("gruesa_15", m), BLANCO) + 12;
			for (int i = 0; sueltos && i < n.size(); i++) {
				p.caja(dx, m - 10.5F, 25, 21, 6, color(n.get(i)));
				p.borde(dx, m - 10.5F, 25, 21, 6, 1, 0x50FFFFFF);
				centro(p, "gruesa_13", String.valueOf(n.get(i)), dx + 12.5F, m, BLANCO);
				dx += 28;
			}
			derecha(p, "Con ¤" + cuanto + " recibes ¤" + cuanto * Tapete.paga(c), x + w - 16, m, CREMA);
			return;
		} else if (this.resultado()) {
			dice = "Sale el " + this.mesa.numero() + (this.mesa.numero() == 0 ? "" : Tapete.ROJOS.contains(this.mesa.numero()) ? " rojo" : " negro");
			int recibe = Tapete.paga(this.mesa.puestas(), this.mesa.numero());
			derecha = pagado == 0 ? "" : recibe > 0 ? "Recibes ¤" + recibe : "Esta vez, nada";
		} else if (fase == RuletaPayload.GIRA) {
			dice = "La bola está girando";
			derecha = pagado > 0 ? "Has apostado ¤" + pagado : "";
		} else if (total > 0) {
			dice = "Tu apuesta";
			derecha = "¤" + (total + this.pagado()) + " de ¤" + Tapete.POR_TIRADA;
		} else if (this.pagado() > 0) {
			dice = "Ya has apostado";
			derecha = "¤" + pagado;
		} else {
			dice = "Toca un número, o la línea entre varios";
			derecha = "Botón derecho: quitar";
		}
		p.texto("gruesa_13", dice, x + 16, medio("gruesa_13", m), color);
		derecha(p, derecha, x + w - 16, m, derecha.indexOf('¤') < 0 ? SUAVE : CREMA);
	}

	private static void derecha(Pintor p, String t, float x, float y, int color) {
		p.texto("fina_14", t, x - p.mide("fina_14", t), medio("fina_14", y), color);
	}

	/** Donde descansa cada ficha de las que se pueden elegir: la elegida, sobre el suyo encendido. */
	static void platillo(Pintor p, float x, float y, float w, float h, boolean suya, boolean encima) {
		if (suya) {
			p.caja(x, y, w, h, 12, 0xFFB04352, 0xFF6E2432, false);
		} else {
			p.caja(x, y, w, h, 12, encima ? 0x70000000 : 0x46000000);
		}
	}

	private void ordenes(Pintor p) {
		float x = this.tx, y = this.ty + 3 * this.ch + 2 * this.cg + 78, w = this.w - this.tx - 12;
		boolean estrecha = this.cw < COLUMNA - 2;
		float cada = estrecha ? 54 : 62, uno = estrecha ? 95 : 98, otro = estrecha ? 81 : 86;
		for (int i = 0; i < FICHAS.length; i++) {
			int cual = i;
			float cx = x + cada * i, medio = cx + (cada - 4) / 2;
			boolean encima = this.zona(cx, y, cada - 4, 74, () -> elegida = cual), suya = i == elegida;
			platillo(p, cx, y, cada - 4, 74, suya, encima);
			ficha(p, medio, y + 37 - (suya ? 1 : 0), suya ? 49 : encima ? 44 : 41, FICHAS[i], FICHAS[i]);
		}
		x += 4 * cada + 6;
		int total = Tapete.suma(this.pone), ultimas = Tapete.suma(this.mesa.ultimas());
		this.orden(p, x, y, uno - 4, "Deshacer", "deshacer", !this.deshacer.isEmpty(), this::volver);
		this.orden(p, x + uno, y, otro - 4, "Borrar", "borrar", total > 0, this::borrar);
		this.orden(p, x, y + 39, uno - 4, "Repetir", "repetir", ultimas > 0 && this.pagado() == 0, this::repetir);
		this.orden(p, x + uno, y + 39, otro - 4, "Doblar", "×2", total > 0, this::doblar);
		x += uno + otro + 4;
		w = this.tx + w - x;
		boolean gira = this.mesa.fase() == RuletaPayload.GIRA, otra = total == 0 && ultimas > 0 && this.pagado() == 0;
		int cuanto = total > 0 ? total : otra ? ultimas : this.pagado(), faltan = total > 0 || otra ? cuanto - this.mesa.saldo() : 0;
		boolean puede = !gira && !this.espera && faltan <= 0 && (total > 0 || otra);
		String dice = gira ? "No va más" : faltan > 0 ? "Te faltan" : total > 0 ? "Apostar" : otra ? "Repetir apuesta" : cuanto > 0 ? "Apostado" : "Apostar";
		if (puede) {
			boolean encima = this.zona(x, y, w, 74, this::apostar);
			VentanaPropia.macizo(p, x, y, w, 74, 0xFFFFDE7C, 0xFFF0AC36, 0xFFFFF0B8, encima ? 1 : 0, 0);
		} else {
			VentanaPropia.macizo(p, x, y, w, 74, 0xFF5A4248, 0xFF402C32, 0xFF7A6066, 0, 0);
		}
		int tinta = puede ? TINTA : SUAVE;
		cuanto = faltan > 0 ? faltan : cuanto;
		p.centrado(otra && !gira && faltan <= 0 ? "gruesa_18" : "gruesa_21", dice, x + w / 2, y + (cuanto > 0 ? 32 : 43), w - 14, tinta);
		if (cuanto > 0) {
			centro(p, "gruesa_18", "¤" + cuanto, x + w / 2, y + 51, tinta);
		}
	}

	/** @param icono uno de la carpeta «ruleta», o dos letras */
	private void orden(Pintor p, float x, float y, float w, String t, String icono, boolean puede, Runnable que) {
		boolean encima = puede && this.zona(x, y, w, 35, que);
		p.alfa = puede ? 1 : .45F;
		VentanaPropia.macizo(p, x, y, w, 35, 0xFFA83644, 0xFF701E2C, 0xFFDE807E, encima ? 1 : 0, 0);
		if (icono.length() > 2) {
			p.girar(x + 16, y + 16, 1, 0);
			p.imagenDe("ruleta/" + icono, -8, -8, 16, CREMA);
			p.soltar();
		} else {
			centro(p, "gruesa_13", icono, x + 16, y + 16, CREMA);
		}
		p.desde("gruesa_13", t, x + 28, medio("gruesa_13", y + 16), w - 32, CREMA);
		p.alfa = 1;
	}
}
