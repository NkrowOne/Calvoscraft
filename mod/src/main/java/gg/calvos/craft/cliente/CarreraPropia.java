package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.red.CarreraClic;
import gg.calvos.craft.red.CarreraPayload;
import gg.calvos.craft.red.CarreraPayload.Alguien;
import gg.calvos.craft.red.CarreraPayload.Cerdo;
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
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * La carrera de cerdos del Casino con el modpack. Se elige uno en su tarima y, cuando salen, la carrera se ve en directo, con una cámara que sigue al grupo; al final, el podio. Lo que pasa lo cuenta el servidor (juego/VentanaCarrera.java).
 * Los cerdos, el público, la tierra, el barro y las vallas los dibuja herramientas/generar_carrera.py; las fichas son las de la ruleta.
 */
public final class CarreraPropia extends Screen {
	private static final int CABECERA = 54, MARGEN = 14, BARRA = 66, ENTRE = 10, TARIMA = 284;
	/** Lo que mide la pista entera, de la salida a la meta; lo que hay antes y después; y lo que mide la imagen de la tierra, que se repite. */
	private static final float LARGO = 2300, ANTES = 226, DESPUES = 190, TIERRA = 896;
	/** Los dibujos de una zancada, lo que avanzan con ella y lo que mide cada uno de ancho por cada punto de alto. */
	private static final int PASOS = 8;
	private static final float ZANCADA = 74, ANCHO = 144 / 108F;
	/** Cuánto se levantan antes y después de cada valla, en milésimas de la pista, como en la de verdad. */
	private static final float VUELA = 34;
	/** En milisegundos: lo que tarda en salir el podio y lo que se queda si no se toca nada. */
	private static final long PODIO = 900, QUEDA = 12_000;
	/** Lo que se espera a la salida después de una carrera, en tics: con eso el reloj está lleno. */
	private static final float ESPERA = 500;

	private static final int BLANCO = 0xFFFFFFFF, CREMA = 0xFFF6EFE2, SUAVE = 0xFFD9BEB4, ORO = 0xFFFFD66E, TINTA = 0xFF3E2608, CORAL = 0xFFFF9C94, TENUE = 0xFFB08E88;
	private static final Identifier ESTRELLA = Identifier.withDefaultNamespace("textures/particle/crit.png");
	private static final int[] METAL = {0xFFFFD45E, 0xFFDCE4EE, 0xFFE9A36A}, SOMBRA = {0xFFB8801E, 0xFF8490A4, 0xFF9A5A30};

	private record Zona(float x, float y, float w, float h, Runnable que) {
	}

	private static int elegida, cerdo = -1;

	private CarreraPayload mesa;
	private List<Cerdo> cerdos = List.of();
	private List<Integer> pista = List.of();
	/** La carrera que acaba de terminar, mientras se enseña; y cuándo terminó. */
	private CarreraPayload fin;
	private long acabo;
	private long llega = Util.getMillis(), avisado, pedido, pintado, vuelve;
	private String aviso = "";
	private boolean mano;
	/** De dónde a dónde va cada cerdo mientras llega lo siguiente, en milésimas; cuándo ha tropezado; y cuánto destaca su tarjeta. */
	private final float[] desde = new float[6], hasta = new float[6], sale = new float[6];
	private final long[] cae = new long[6];
	private float camara = -1, unidad = 1, ratonX, ratonY, x0, y0;
	private final List<Zona> zonas = new ArrayList<>();
	private int w, h;
	private long elegido = Util.getMillis();

	private CarreraPropia(CarreraPayload mesa) {
		super(Component.literal("Carrera de cerdos"));
		this.poner(mesa);
		if (!mesa.mia().isEmpty()) {
			cerdo = mesa.mia().getFirst();
		} else if (cerdo < 0) {
			cerdo = (int) (Util.getMillis() / 50 % 6);
		}
		this.sale[cerdo] = 1;
	}

	// ---- Lo que cuenta el servidor ----

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(CarreraPayload.TYPE, CarreraPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CarreraClic.TYPE, CarreraClic.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(CarreraPayload.TYPE, (m, contexto) -> recibir(m));
	}

	private static void recibir(CarreraPayload m) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof CarreraPropia v) {
			// Si llega dos veces que se abra, sigue la que hay: al cambiarla por otra, se le diría al servidor que se ha cerrado.
			if (m.que() == CarreraPayload.CIERRA) {
				v.onClose();
			} else {
				v.poner(m);
			}
		} else if (m.que() == CarreraPayload.ABRE) {
			mc.gui.setScreen(new CarreraPropia(m));
		}
	}

	private void poner(CarreraPayload m) {
		long ahora = Util.getMillis();
		boolean sigue = this.mesa != null && m.fase() >= CarreraPayload.CARRERA && this.mesa.fase() >= CarreraPayload.CARRERA;
		for (int c = 0; c < this.hasta.length && c < m.va().size(); c++) {
			float va = m.va().get(c), donde = this.donde(c);
			if (sigue && m.fase() == CarreraPayload.CARRERA && va - this.hasta[c] < 2 && va > 30) {
				this.cae[c] = ahora;
			}
			this.desde[c] = sigue ? Math.min(donde, va) : va;
			this.hasta[c] = va;
		}
		this.mesa = m;
		this.llega = ahora;
		this.pedido = 0;
		if (!m.cerdos().isEmpty()) {
			this.cerdos = m.cerdos();
			this.pista = m.pista();
		}
		if (m.que() == CarreraPayload.ACABA) {
			this.fin = m;
			this.acabo = ahora;
		} else if (m.fase() == CarreraPayload.SALIDA || m.fase() == CarreraPayload.CARRERA) {
			this.fin = null;
		}
		if (!m.aviso().isEmpty()) {
			this.aviso = m.aviso();
			this.avisado = ahora;
		}
	}

	/** Por dónde va un cerdo ahora mismo: entre lo último que se sabe y lo anterior, para que no vaya a saltos. */
	private float donde(int c) {
		return this.desde[c] + (this.hasta[c] - this.desde[c]) * Math.min(1.3F, (Util.getMillis() - this.llega) / (50F * CarreraPayload.PASO));
	}

	/** Si se ve la pista: mientras corren y, después, hasta que se cierra el podio. */
	private boolean corren() {
		return this.mesa.fase() == CarreraPayload.SALIDA || this.mesa.fase() == CarreraPayload.CARRERA || this.acaba();
	}

	private boolean acaba() {
		return this.fin != null && Util.getMillis() - this.acabo < QUEDA;
	}

	/** Los tics que faltan para que salgan. */
	private float tics() {
		return Math.max(0, this.mesa.tics() - (Util.getMillis() - this.llega) / 50F);
	}

	private boolean admite() {
		return this.mesa.mia().isEmpty() && !this.corren() && this.tics() > CarreraPayload.CIERRE;
	}

	private int color(int c) {
		return 0xFF000000 | this.cerdos.get(c).color();
	}

	// ---- Lo que se hace ----

	private void elegir(int c) {
		if (c != cerdo) {
			cerdo = c;
			this.elegido = Util.getMillis();
		}
	}

	/** Hasta que conteste el servidor, no se vuelve a pedir nada; si no contesta, un segundo. */
	private boolean espera() {
		return Util.getMillis() - this.pedido < 1000;
	}

	private void apostar() {
		if (!this.espera() && this.pausa() && this.admite() && RuletaPropia.FICHAS[elegida] <= this.mesa.saldo()) {
			this.pedido = Util.getMillis();
			this.aviso = "";
			ClientPlayNetworking.send(new CarreraClic(CarreraClic.APUESTA, cerdo, RuletaPropia.FICHAS[elegida]));
		}
	}

	/** Del podio, a elegir para la siguiente. */
	private void siguiente() {
		this.fin = null;
		this.elegido = this.vuelve = Util.getMillis();
	}

	/** El botón de apostar sale donde estaba el de seguir: un clic que iba a aquel no debe apostar. */
	private boolean pausa() {
		return Util.getMillis() - this.vuelve > 900;
	}

	@Override
	public void removed() {
		if (ClientPlayNetworking.canSend(CarreraClic.TYPE)) {
			ClientPlayNetworking.send(new CarreraClic(CarreraClic.CIERRA, 0, 0));
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		float x = (float) e.x() / this.unidad - this.x0, y = (float) e.y() / this.unidad - this.y0;
		if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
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
		int ficha = e.key() - InputConstants.KEY_1, lado = e.key() == InputConstants.KEY_RIGHT ? 1 : e.key() == InputConstants.KEY_LEFT ? -1 : e.key() == InputConstants.KEY_DOWN ? 2 : e.key() == InputConstants.KEY_UP ? -2 : 0;
		if (this.corren()) {
			if (!Campo.intro(e) || !this.acaba()) {
				return super.keyPressed(e);
			}
			this.siguiente();
		} else if (ficha >= 0 && ficha < RuletaPropia.FICHAS.length) {
			elegida = ficha;
		} else if (lado != 0 && this.mesa.mia().isEmpty()) {
			this.elegir(Math.floorMod(cerdo + lado, this.cerdos.size()));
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

	private boolean zona(float x, float y, float w, float h, Runnable que) {
		this.zonas.add(new Zona(x, y, w, h, que));
		boolean encima = this.ratonX >= x && this.ratonX < x + w && this.ratonY >= y && this.ratonY < y + h;
		this.mano |= encima;
		return encima;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		Pintor p = new Pintor(g);
		long ahora = Util.getMillis();
		float paso = Math.min(100, ahora - this.pintado);
		this.pintado = ahora;
		this.unidad = p.unidad();
		this.w = Math.min(p.ancho - 32, VitrinaPropia.ANCHO);
		this.h = Math.min(p.alto - 24, VitrinaPropia.ALTO);
		this.x0 = Math.round((p.ancho - this.w) / 2F);
		this.y0 = Math.round((p.alto - this.h) / 2F);
		this.ratonX = raton / this.unidad - this.x0;
		this.ratonY = altura / this.unidad - this.y0;
		this.zonas.clear();
		this.mano = false;
		VentanaPropia.tintar(Tinte.ROJO);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		p.girar(this.x0, this.y0, 1, 0);
		VentanaPropia.marco(p, 0, 0, this.w, this.h);
		this.cabecera(p);
		float y = CABECERA + 12, ancho = this.w - 2 * MARGEN, alto = this.h - y - ENTRE - BARRA - MARGEN;
		if (this.corren()) {
			this.directo(p, MARGEN, y, ancho, alto, paso);
			this.sigue(p, MARGEN, y + alto + ENTRE, ancho);
		} else {
			this.camara = -1;
			for (int c = 0; c < this.sale.length; c++) {
				this.sale[c] += ((c == cerdo ? 1 : 0) - this.sale[c]) * (1 - (float) Math.exp(-paso / 70));
			}
			this.tarima(p, MARGEN, y, TARIMA, alto);
			this.tarjetas(p, MARGEN + TARIMA + ENTRE, y, ancho - TARIMA - ENTRE, alto);
			this.barra(p, MARGEN, y + alto + ENTRE, ancho);
		}
		p.soltar();
		p.fin();
		if (this.mano) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	private void cabecera(Pintor p) {
		VentanaPropia.cabecera(p, 0, 0, this.w, CABECERA, "feria_c", 420, CABECERA);
		VentanaPropia.bajoCabecera(p, 0, CABECERA, this.w);
		p.figura("carrera", 10, -8, 64);
		p.texto("gruesa_21", "Carrera de cerdos", 84, RuletaPropia.medio("gruesa_21", 20), BLANCO);
		boolean avisa = !this.aviso.isEmpty() && Util.getMillis() - this.avisado < 5000, corren = this.corren();
		float mide = Monedas.todo(this.mesa.saldo(), 15) + 24;
		// Lo que se cuenta de la carrera va abajo, en grande: aquí, lo que se ha apostado.
		String dice = avisa ? this.aviso : !corren ? this.mesa.frase() : this.mia() == null ? "En directo desde el jardín del Casino" : "Has apostado ¤" + this.mia().get(1) + " por " + this.cerdos.get(this.mia().getFirst()).nombre();
		p.desde("fina_12", dice, 85, RuletaPropia.medio("fina_12", 39), this.w - 150 - mide, avisa ? CORAL : VentanaPropia.ACOMPANA);
		p.caja(this.w - 50 - mide, 13, mide, 28, 14, 0xD8240A14);
		Monedas.pintar(p, this.mesa.saldo(), this.w - 62, 34.5F, 15, 0);
		MapaPropio.cerrar(p, this.w - 41, 13, this.zona(this.w - 41, 13, 28, 28, this::onClose));
	}

	/** El cerdo de quien mira, cuánto ha puesto y lo que recibe, o null. Con el podio a la vista, los de la carrera que ha acabado. */
	private List<Integer> mia() {
		List<Integer> l = this.acaba() ? this.fin.mia() : this.mesa.mia();
		return l.isEmpty() ? null : l;
	}

	private static float suave(float u) {
		u = Mth.clamp(u, 0, 1);
		return 1 - (1 - u) * (1 - u) * (1 - u);
	}

	// ---- Elegir ----

	/** El cerdo elegido, en su tarima, y lo que se recibe si gana. */
	private void tarima(Pintor p, float x, float y, float w, float h) {
		long ahora = Util.getMillis();
		Cerdo c = this.cerdos.get(cerdo);
		int luz = VitrinaPropia.encendido(this.color(cerdo));
		float medio = x + w / 2, bloque = Math.min(92, h * .30F), pies = y + h - 122, lado = Math.min(196, h * .66F);
		VitrinaPropia.fondo(p, "feria", .5F, x, y, w, h, medio, pies - .28F * bloque, pies, bloque, luz);
		VitrinaPropia.podio(p, medio, pies, bloque, luz);
		// Al elegirlo cae en la tarima; después, respira y, de vez en cuando, da un brinco.
		float entra = suave((ahora - this.elegido) / 320F), ciclo = (ahora - this.elegido) % 5200 / 5200F, brinca = ciclo > .9F ? Mth.sin((ciclo - .9F) * 10 * Mth.PI) * 11 : 0, respira = 1 + .010F * Mth.sin(ahora % 100_000 / 420F);
		VitrinaPropia.sombra(p, medio, pies + 7, lado * (.86F - brinca * .012F) * entra);
		p.alfa = entra;
		p.girar(medio, pies + 15 - brinca - 26 * (1 - entra), 1, 0);
		p.imagenDe("cerdo/entero_" + (cerdo + 1), -lado / 2, -lado * .86F * respira, Math.round(lado), Math.round(lado * respira), BLANCO);
		p.soltar();
		p.alfa = 1;
		float ty = y + h - 84;
		p.caja(x + 1, ty - 14, w - 2, 20, 0, 0x000A0816, 0xB80A0816, false);
		p.caja(x + 1, ty + 6, w - 2, h - (ty - y), 0, 0xB80A0816);
		VitrinaPropia.enmarcar(p, x, y, w, h, luz);
		p.centrado("gruesa_21", c.nombre(), medio, ty + 14, w - 24, BLANCO);
		Parrafo.enLinea(p, "fina_12", c.lema(), medio - Math.min(w - 28, p.mide("fina_12", c.lema())) / 2F, ty + 31, w - 28, SUAVE, ahora - this.elegido);
		List<Integer> mia = this.mia();
		int pone = mia != null ? mia.get(1) : RuletaPropia.FICHAS[elegida];
		String si = mia == null || mia.getFirst() == cerdo ? "Si gana, recibes" : "Con ¤" + pone + " serían", premio = "¤" + pone * c.paga();
		float dice = p.mide("fina_14", si), vale = p.mide("gruesa_18", premio), mide = dice + vale + 36, px = medio - mide / 2;
		p.caja(px, ty + 42, mide, 31, 15.5F, 0xD8240A14);
		p.texto("fina_14", si, px + 14, RuletaPropia.medio("fina_14", ty + 57.5F), CREMA);
		p.texto("gruesa_18", premio, px + 22 + dice, RuletaPropia.medio("gruesa_18", ty + 57.5F), ORO);
		this.reloj(p, x + 9, y + 9);
	}

	/** Lo que queda para apostar o, con las apuestas cerradas, para que salgan: en una esquina de la tarima, sin tocar al cerdo. */
	private void reloj(Pintor p, float x, float y) {
		float quedan = this.tics();
		if (quedan <= 0) {
			return;
		}
		boolean cerradas = quedan <= CarreraPayload.CIERRE, hecha = this.mia() != null, salida = cerradas || hecha;
		float para = salida ? quedan : quedan - CarreraPayload.CIERRE, alto = 34, r = 12.5F;
		int s = Mth.ceil(para / 20), color = cerradas || s <= 5 ? CORAL : ORO;
		String dice = salida ? "para la salida" : "para apostar";
		p.caja(x, y, alto + p.mide("gruesa_10", dice) + 17, alto, alto / 2, 0xB0140810);
		float cx = x + alto / 2, cy = y + alto / 2;
		RuletaPropia.anillo(p, cx, cy, r, 1, 0x70000000);
		RuletaPropia.anillo(p, cx, cy, r, Mth.clamp(para / (hecha ? ESPERA : cerradas ? CarreraPayload.CIERRE : ESPERA - CarreraPayload.CIERRE), 0, 1), color);
		RuletaPropia.centro(p, "gruesa_13", String.valueOf(s), cx, cy, BLANCO);
		p.texto("gruesa_10", dice, x + alto + 4, RuletaPropia.medio("gruesa_10", cy), CREMA);
	}

	private void tarjetas(Pintor p, float x, float y, float w, float h) {
		float pie = 34, cw = (w - 8) / 2, ch = (h - pie - 3 * 8) / 3;
		// La elegida, la última: su sombra cae sobre las demás.
		for (int vez = 0; vez < 2; vez++) {
			for (int c = 0; c < this.cerdos.size(); c++) {
				if (vez == 1 == (c == cerdo)) {
					this.tarjeta(p, c, x + c % 2 * (cw + 8), y + c / 2 * (ch + 8), cw, ch);
				}
			}
		}
		float py = y + h - pie, m = py + pie / 2;
		VentanaPropia.hueco(p, x, py, w, pie);
		List<Integer> ultimos = this.mesa.ultimos();
		p.texto("fina_12", ultimos.isEmpty() ? "Todavía no ha ganado nadie" : "Últimos ganadores", x + 14, RuletaPropia.medio("fina_12", m), SUAVE);
		float fx = x + 26 + p.mide("fina_12", "Últimos ganadores");
		for (int k = 0; k < ultimos.size() && fx + 30 < x + w; k++) {
			// El último, el primero y el más grande.
			int lado = k == 0 ? 30 : 25;
			p.alfa = 1 - .11F * k;
			p.imagenDe("cerdo/cara_" + (ultimos.get(k) + 1), fx, m - lado / 2F - (k == 0 ? 1 : 0), lado, BLANCO);
			p.alfa = 1;
			fx += lado + 7;
		}
	}

	private void tarjeta(Pintor p, int c, float x, float y, float w, float h) {
		Cerdo q = this.cerdos.get(c);
		List<Integer> mia = this.mia();
		boolean suya = mia != null && mia.getFirst() == c, encima = this.zona(x, y, w, h, () -> this.elegir(c)) && c != cerdo;
		float e = this.sale[c], k = VitrinaPropia.SALE * e;
		int color = this.color(c), m = ARGB.srgbLerp(encima ? .30F : .20F, 0xFF35121C, color);
		x -= k;
		y -= k;
		w += 2 * k;
		h += 2 * k;
		VitrinaPropia.carta(p, x, y, w, h, 10, color, m, ARGB.srgbLerp(.35F, m, 0xFF12060C), ARGB.srgbLerp(encima ? .75F : .45F, 0xFF4A2430, color), e);
		float medio = y + h / 2, lado = Math.min(62, h - 12), tx = x + lado + 18;
		p.imagenDe("escena/brillo", x + 8 - lado * .2F, medio - lado * .7F, Math.round(lado * 1.4F), Math.round(lado * 1.4F), ARGB.color(Math.round(60 + 60 * e), 0xFFFFFFFF));
		p.imagenDe("cerdo/cara_" + (c + 1), x + 9, medio - lado / 2, Math.round(lado), BLANCO);
		String paga = "×" + q.paga();
		float pw = Math.max(52, p.mide("gruesa_26", paga) + 20), px = x + w - 9 - pw, libre = px - tx - 6;
		p.caja(px, medio - 22, pw, 44, 10, ARGB.srgbLerp(e, 0x66000000, 0x8C12060C));
		RuletaPropia.centro(p, "gruesa_26", paga, px + pw / 2, medio, ORO);
		p.desde(p.mide("gruesa_15", q.nombre()) <= libre ? "gruesa_15" : "gruesa_13", q.nombre(), tx, medio - 11, libre, BLANCO);
		// Lo que gana, en una barra: la favorita, tres de cada diez.
		float bw = Math.min(84, libre - 44), va = q.gana() / 300F;
		p.caja(tx, medio - 2, bw, 7, 3.5F, 0x70000000);
		p.caja(tx, medio - 2, Math.max(7, bw * va), 7, 3.5F, ARGB.srgbLerp(e, VitrinaPropia.encendido(color), 0xFFFFFFFF));
		p.texto("gruesa_10", q.gana() / 10 + (q.gana() % 10 == 0 ? "" : "," + q.gana() % 10) + " %", tx + bw + 7, medio + 5.5F, e > .5F ? BLANCO : CREMA);
		this.caras(p, c, tx, medio + 13, libre, suya);
	}

	/** Quién ha apostado por un cerdo. */
	private void caras(Pintor p, int c, float x, float y, float w, boolean suya) {
		List<Alguien> l = this.mesa.apuestas().stream().filter(a -> a.cerdo() == c).toList();
		if (l.isEmpty() || this.minecraft.player == null) {
			return;
		}
		var conexion = this.minecraft.getConnection();
		if (l.size() == 1) {
			Alguien a = l.getFirst();
			this.cara(p, conexion, a, x, y);
			p.desde("gruesa_10", (suya ? "Tú" : a.nombre()) + ", ¤" + a.monedas(), x + 21, y + 11.5F, w - 21, CREMA);
			return;
		}
		int caben = Math.min(l.size(), Math.max(2, (int) ((w - 20) / 19)));
		for (int k = 0; k < caben; k++) {
			this.cara(p, conexion, l.get(k), x + 19 * k, y);
		}
		if (l.size() > caben) {
			p.texto("gruesa_10", "+" + (l.size() - caben), x + 19 * caben + 1, y + 11.5F, CREMA);
		}
	}

	private void cara(Pintor p, ClientPacketListener conexion, Alguien a, float x, float y) {
		var info = conexion == null ? null : conexion.getPlayerInfo(a.id());
		p.cara((info != null ? info.getSkin() : DefaultPlayerSkin.get(a.id())).body().texturePath(), info == null || info.showHat(), x, y, 16, 3, 0);
	}

	// ---- La barra de debajo ----

	private void barra(Pintor p, float x, float y, float w) {
		List<Integer> mia = this.mia();
		float medio = y + BARRA / 2F;
		if (mia != null) {
			VentanaPropia.hueco(p, x, y, w, BARRA);
			this.suya(p, x, y, mia, this.tics() > CarreraPayload.CIERRE ? "Esperando a la salida" : "Están a punto de salir", x + w);
			return;
		}
		if (!this.admite()) {
			VentanaPropia.hueco(p, x, y, w, BARRA);
			RuletaPropia.centro(p, "gruesa_15", this.tics() > 0 ? "Apuestas cerradas: están a punto de salir" : "La próxima carrera empieza enseguida", x + w / 2, medio, SUAVE);
			return;
		}
		float cada = 68;
		for (int i = 0; i < RuletaPropia.FICHAS.length; i++) {
			int cual = i;
			float cx = x + cada * i, centro = cx + (cada - 6) / 2;
			boolean encima = this.zona(cx, y, cada - 6, BARRA, () -> elegida = cual), suya = i == elegida;
			RuletaPropia.platillo(p, cx, y, cada - 6, BARRA, suya, encima);
			RuletaPropia.ficha(p, centro, medio - (suya ? 1 : 0), suya ? 50 : encima ? 44 : 41, RuletaPropia.FICHAS[i], RuletaPropia.FICHAS[i]);
		}
		float bx = x + 4 * cada + 4, bw = w - 4 * cada - 4;
		int cuanto = RuletaPropia.FICHAS[elegida], faltan = cuanto - this.mesa.saldo();
		if (faltan > 0) {
			VentanaPropia.macizo(p, bx, y, bw, BARRA, 0xFF5A4248, 0xFF402C32, 0xFF7A6066, 0, 0);
			RuletaPropia.centro(p, "gruesa_18", "Te faltan ¤" + faltan, bx + bw / 2, medio, CORAL);
			return;
		}
		boolean encima = this.zona(bx, y, bw, BARRA, this::apostar);
		VentanaPropia.macizo(p, bx, y, bw, BARRA, 0xFFFFDE7C, 0xFFF0AC36, 0xFFFFF0B8, encima && !this.espera() && this.pausa() ? 1 : 0, 0);
		// El precio, en su hueco oscuro, para que la moneda se vea encendida.
		String t = "Apostar por " + this.cerdos.get(cerdo).nombre(), precio = "¤" + cuanto;
		float dice = p.mide("gruesa_18", t), vale = p.mide("gruesa_18", precio) + 20, dx = bx + bw / 2 - (dice + 12 + vale) / 2, alto = medio - 1;
		p.texto("gruesa_18", t, dx, RuletaPropia.medio("gruesa_18", alto), TINTA);
		p.caja(dx + dice + 12, alto - 15, vale, 30, 15, 0xC8240A14);
		p.texto("gruesa_18", precio, dx + dice + 22, RuletaPropia.medio("gruesa_18", alto), ORO);
	}

	/** Quién corre por el que mira, cómo va y lo que puede recibir. @param der hasta dónde llega. @return dónde acaba lo de la izquierda */
	private float suya(Pintor p, float x, float y, List<Integer> mia, String como, float der) {
		int c = mia.getFirst();
		float medio = y + BARRA / 2F;
		p.caja(x + 8, y + 8, BARRA - 16, BARRA - 16, 10, ARGB.srgbLerp(.35F, this.color(c), 0xFF1A0A10));
		p.imagenDe("cerdo/cara_" + (c + 1), x + 11, y + 11, BARRA - 22, BARRA - 22, BLANCO);
		float tx = x + BARRA + 4, ancho = Math.max(p.mide("gruesa_15", this.cerdos.get(c).nombre()), p.mide("fina_12", como));
		p.texto("gruesa_15", this.cerdos.get(c).nombre(), tx, medio - 3, BLANCO);
		p.texto("fina_12", como, tx, medio + 15, SUAVE);
		String premio = "¤" + mia.get(1) * this.cerdos.get(c).paga();
		float vale = p.mide("gruesa_18", premio), si = p.mide("fina_12", "Si gana, recibes"), cw = Math.max(vale, si) + 28, cx = der - 9 - cw;
		p.caja(cx, y + 9, cw, BARRA - 18, 10, 0x7A000000);
		p.texto("fina_12", "Si gana, recibes", cx + (cw - si) / 2, medio - 6, CREMA);
		p.texto("gruesa_18", premio, cx + (cw - vale) / 2, medio + 15, ORO);
		return tx + ancho;
	}

	// ---- La carrera ----

	private float sitio(float milesimas) {
		return ANTES + LARGO * milesimas / 1000;
	}

	/** La pista, con la cámara siguiendo al grupo. @param paso los milisegundos desde el dibujo anterior */
	private void directo(Pintor p, float x, float y, float w, float h, float paso) {
		long ahora = Util.getMillis();
		float[] va = new float[this.cerdos.size()];
		float primero = 0, ultimo = Float.MAX_VALUE;
		for (int c = 0; c < va.length; c++) {
			va[c] = this.donde(c);
			primero = Math.max(primero, va[c]);
			ultimo = Math.min(ultimo, va[c]);
		}
		float todo = ANTES + LARGO + DESPUES, ve = Mth.clamp(Math.max(this.sitio((primero + ultimo) / 2) - w * .55F, this.sitio(primero) - w + 120), 0, todo - w);
		this.camara = this.camara < 0 ? ve : this.camara + (ve - this.camara) * (1 - (float) Math.exp(-paso / 260));
		float cam = this.camara, grada = Math.round(h * .215F), calle = (h - grada) / va.length, py = y + grada;
		boolean sale = this.mesa.fase() == CarreraPayload.SALIDA, acaba = this.acaba();
		p.caja(x - 1, y - 1, w + 2, h + 2, 13, 0xFF7A3A46);
		p.recortar(x, y, w, h);
		this.grada(p, x, y, w, grada, cam, sale ? .45F : acaba ? 1.7F : 1);
		this.suelo(p, x, py, w, calle, cam);
		float alto = calle * 1.34F, ancho = alto * ANCHO;
		for (int c = 0; c < va.length; c++) {
			float pies = py + (c + 1) * calle - calle * .13F;
			this.vallas(p, x - cam - ancho * .52F, pies, calle, true);
			this.corredor(p, c, x + this.sitio(va[c]) - cam, pies, ancho, alto, calle, va[c], sale);
			this.vallas(p, x - cam - ancho * .52F, pies, calle, false);
		}
		this.nombres(p, x, py, calle, acaba);
		this.mapa(p, x + w / 2, y + 16, va);
		p.sinRecortar();
		p.borde(x, y, w, h, 12, 1, 0x60FFD0A0);
		p.esquinas(x - 1, y - 1, w + 2, h + 2, 13, VentanaPropia.PANEL, VentanaPropia.PANEL);
		if (sale) {
			this.rotulo(p, x + w / 2, py + calle * 3, "¡Preparados!", suave((ahora - this.llega) / 250F));
		} else if (acaba) {
			this.podio(p, x, y, w, h, ahora - this.acabo);
		}
	}

	/** La gente, en dos filas, con la feria detrás. @param ganas lo que se mueven */
	private void grada(Pintor p, float x, float y, float w, float h, float cam, float ganas) {
		float t = Util.getMillis() % 1_000_000 / 1000F;
		p.caja(x, y, w, h, 0, 0xFF1A1440, 0xFF6A2C56, false);
		int cw = 1000, ch = Math.round(cw * 72 / 780F);
		p.imagenDe("escena/feria", x - 40 - cam * .05F, y + h - ch - 6, cw, ch, 0xFFFFE8F0);
		float alto = h * .74F, cada = alto * 256 / 144F;
		for (int fila = 0; fila < 2; fila++) {
			float corre = cam * (fila == 0 ? .34F : .5F) + (fila == 0 ? cada / 2 : 0), suelo = y + h - (fila == 0 ? h * .26F : 5), k = fila == 0 ? .86F : 1;
			p.caja(x, suelo - 2, w, y + h - suelo + 2, 0, fila == 0 ? 0xFF4A2030 : 0xFF6E3040, fila == 0 ? 0xFF341624 : 0xFF4A2030, false);
			for (int i = (int) (corre / cada) - 1; i * cada - corre < w; i++) {
				float salta = Math.abs(Mth.sin(t * 5.2F + i * 1.9F + fila)) * 4.5F * ganas;
				p.imagenDe("cerdo/publico_" + (Math.floorMod(i * 2 + fila, 3) + 1), x + i * cada - corre, suelo - alto * k - salta + 3, Math.round(cada * k), Math.round(alto * k), fila == 0 ? 0xFFA08898 : BLANCO);
			}
		}
		// Delante, la valla con banderines de los seis colores.
		p.caja(x, y + h - 9, w, 9, 0, 0xFFF4E6CC, 0xFFCDB48E, false);
		for (int i = (int) (cam / 22); i * 22 - cam < w; i++) {
			float bx = x + i * 22 - cam + 11;
			p.cinta(new float[] {bx, bx}, new float[] {y + h - 8.5F, y + h - .5F}, new float[] {13, .6F}, new int[] {this.color(Math.floorMod(i, 6)), this.color(Math.floorMod(i, 6))}, 2);
		}
	}

	/** La tierra de las seis calles, el barro, la salida, las banderas de la mitad y la meta. */
	private void suelo(Pintor p, float x, float y, float w, float calle, float cam) {
		int alto = Mth.ceil(calle);
		for (int c = 0; c < this.cerdos.size(); c++) {
			float cy = y + c * calle;
			for (float tx = -((cam + c * 211) % TIERRA); tx < w; tx += TIERRA) {
				p.imagenDe("cerdo/tierra", x + tx, cy, (int) TIERRA, alto, c % 2 == 0 ? BLANCO : 0xFFEFE4DC);
			}
			for (int k = 1; k + 1 < CarreraPayload.VALLAS && k + 1 < this.pista.size(); k += 2) {
				float a = this.sitio(this.pista.get(k)) - 50, b = this.sitio(this.pista.get(k + 1)) - 10;
				p.imagenDe("cerdo/barro", x + a - cam, cy + 1, Math.round(b - a), alto - 2, BLANCO);
			}
			// La cuerda entre una calle y otra, con su sombra.
			p.caja(x, cy, w, 5, 0, 0x50000000, 0x00000000, false);
			p.caja(x, cy - 1, w, 2, 0, 0xFFF1E3C6);
		}
		List<Integer> mia = this.mia();
		if (mia != null) {
			// La calle del suyo, encendida de su color.
			int c = mia.getFirst(), luz = VitrinaPropia.encendido(this.color(c));
			float cy = y + c * calle;
			p.caja(x, cy, w, calle, 0, ARGB.color(74, luz), ARGB.color(40, luz), false);
			p.caja(x, cy - 1, w, 2, 0, ARGB.srgbLerp(.45F, luz, BLANCO));
			p.caja(x, cy + calle - 1, w, 2, 0, ARGB.srgbLerp(.45F, luz, BLANCO));
		}
		float salida = x + this.sitio(0) - cam, meta = x + this.sitio(1000) - cam, fin = y + calle * this.cerdos.size();
		// Los cajones de los que salen, cada uno de su color.
		for (int c = 0; c < this.cerdos.size() && salida > x - 20; c++) {
			p.caja(salida - 92, y + c * calle + 3, 12, calle - 6, 3, VitrinaPropia.encendido(this.color(c)), ARGB.srgbLerp(.45F, this.color(c), 0xFF10060A), false);
		}
		p.caja(salida + 3, y, 4, fin - y, 0, 0xD0FFFFFF);
		if (!this.pista.isEmpty()) {
			float mitad = x + this.sitio(this.pista.getFirst()) - cam - 30;
			for (int c = 0; c < this.cerdos.size() && mitad > x - 40 && mitad < x + w + 10; c++) {
				this.bandera(p, mitad, y + (c + 1) * calle - 5, calle, this.color(c), c);
			}
		}
		if (meta < x + w + 30) {
			int filas = Math.round((fin - y) / 7);
			float lado = (fin - y) / filas;
			for (int k = 0; k < 3 * filas; k++) {
				p.caja(meta + k % 3 * lado, y + k / 3 * lado, lado + .3F, lado + .3F, 0, (k % 3 + k / 3) % 2 == 0 ? 0xFFF8F4EC : 0xFF201A1E);
			}
		}
	}

	private void bandera(Pintor p, float x, float pies, float alto, int color, int cual) {
		float t = Util.getMillis() % 1_000_000 / 260F + cual;
		p.caja(x - 3, pies - 1, 8, 3, 1.5F, 0x60000000);
		p.caja(x, pies - alto, 2, alto, 1, 0xFFF6EEDC);
		int n = 6;
		float[] bx = new float[n], by = new float[n], g = new float[n];
		int[] tinte = new int[n];
		for (int k = 0; k < n; k++) {
			bx[k] = x + 2 + k * 3.4F;
			by[k] = pies - alto + 7 + Mth.sin(t + k * .8F) * k * .35F;
			g[k] = 12 - 1.9F * k;
			tinte[k] = ARGB.srgbLerp(.12F + .12F * Mth.sin(t + k * .8F), color, BLANCO);
		}
		p.cinta(bx, by, g, tinte, n);
	}

	/** Las vallas de una calle: el poste de detrás y el de delante del cerdo que la salta son el mismo dibujo, cortado por la mitad. */
	private void vallas(Pintor p, float x, float pies, float calle, boolean detras) {
		int alto = Math.round(calle * 1.02F), ancho = Math.round(alto * 64 / 96F);
		for (int k = CarreraPayload.VALLAS; k < this.pista.size(); k++) {
			float vx = x + this.sitio(this.pista.get(k)) - ancho / 2F;
			if (vx < MARGEN - ancho || vx > this.w) {
				continue;
			}
			if (detras) {
				p.imagenDe("cerdo/valla", vx, pies - alto + 4, ancho, alto, BLANCO);
			} else {
				p.fotograma("cerdo/valla", 0, 2, vx, pies - alto + 4, ancho / 2, alto, BLANCO);
			}
		}
	}

	/** @param x dónde tiene el morro. @param pies dónde pisa. @param va por dónde va, en milésimas */
	private void corredor(Pintor p, int c, float x, float pies, float ancho, float alto, float calle, float va, boolean sale) {
		long ahora = Util.getMillis();
		float salta = 0, t = ahora % 1_000_000 / 1000F;
		for (int k = CarreraPayload.VALLAS; k < this.pista.size(); k++) {
			float d = Math.abs(va - this.pista.get(k)) / VUELA;
			salta = Math.max(salta, 1 - d * d);
		}
		boolean corre = va > .5F && this.hasta[c] - this.desde[c] > .4F, caido = ahora - this.cae[c] < 260;
		// Sin correr, parado con las cuatro patas en el suelo; en la salida, escarba.
		int zancada = salta > .12F ? 2 : corre ? Math.floorMod((int) (this.sitio(va) / ZANCADA * PASOS) + c * 3, PASOS) : 4;
		float tiembla = sale ? Mth.sin(t * 34 + c * 2) * .9F : 0, sube = salta * calle * .62F;
		float ix = x - ancho * .97F + tiembla;
		p.imagenDe("escena/brillo", ix + ancho * .08F, pies - calle * .13F, Math.round(ancho * .84F), Math.round(calle * .30F), ARGB.color(Math.round(150 - 70 * salta), 0xFF000000));
		if (corre && salta <= 0 || sale) {
			this.polvo(p, ix + ancho * .14F, pies, va, c, t, sale);
		}
		p.girar(ix + ancho / 2, pies + calle * .05F - sube, 1, caido ? .34F : -.10F * salta);
		p.fotograma("cerdo/corre_" + (c + 1), zancada, PASOS, -ancho / 2, -alto, Math.round(ancho), Math.round(alto), BLANCO);
		p.soltar();
		if (this.mia() != null && this.mia().getFirst() == c) {
			float fx = ix + ancho * .66F, fy = pies - alto * 1.02F - sube - 3 * Math.abs(Mth.sin(t * 4)), luz = 1.6F;
			p.cinta(new float[] {fx, fx}, new float[] {fy - 11 - luz, fy + luz * 1.6F}, new float[] {16 + 2 * luz, .6F}, new int[] {0xF0140A10, 0xF0140A10}, 2);
			p.cinta(new float[] {fx, fx}, new float[] {fy - 11, fy - .6F}, new float[] {14, .6F}, new int[] {ARGB.srgbLerp(.30F, VitrinaPropia.encendido(this.color(c)), BLANCO), VitrinaPropia.encendido(this.color(c))}, 2);
		}
		if (caido) {
			// Lo que se ve al darse contra una valla.
			for (int k = 0; k < 3; k++) {
				float a = t * 7 + k * Mth.TWO_PI / 3;
				p.particula(ESTRELLA, ix + ancho * .78F + 13 * Mth.cos(a), pies - alto * .86F + 4 * Mth.sin(a), 9, a, 0xFFFFE27A);
			}
		}
	}

	/** Lo que levantan las patas: tierra o barro. */
	private void polvo(Pintor p, float x, float pies, float va, int c, float t, boolean sale) {
		boolean barro = false;
		for (int k = 1; k + 1 < CarreraPayload.VALLAS && k + 1 < this.pista.size(); k += 2) {
			barro |= va > this.pista.get(k) && va < this.pista.get(k + 1);
		}
		int color = barro ? 0xFF4A3226 : 0xFFD8B088;
		for (int k = 0; k < 4; k++) {
			float edad = (t * (sale ? 1.6F : 2.6F) + k * .25F + c * .13F) % 1, r = (barro ? 2 : 3) + 5 * edad;
			p.caja(x - edad * (sale ? 14 : 34) - r - k % 2 * 5, pies - 3 - edad * (barro ? 16 * (1 - edad) * 3 : 9) - r, 2 * r, 2 * r, r, ARGB.color(Math.round((barro ? 210 : 110) * (1 - edad)), color));
		}
	}

	/** En el borde de cada calle, en qué puesto va y quién es. */
	private void nombres(Pintor p, float x, float y, float calle, boolean acaba) {
		List<Integer> orden = acaba ? this.fin.orden() : this.mesa.orden(), mia = this.mia();
		boolean corre = this.mesa.fase() != CarreraPayload.SALIDA;
		for (int c = 0; c < this.cerdos.size(); c++) {
			String nombre = this.cerdos.get(c).nombre();
			int puesto = orden.indexOf(c) + 1;
			boolean suya = mia != null && mia.getFirst() == c, gana = corre && puesto == 1;
			float alto = 20, cy = y + c * calle + (calle - alto) / 2, ancho = p.mide("gruesa_10", nombre) + 41, medio = cy + alto / 2;
			p.caja(x + 7, cy, ancho, alto, 7, suya ? ARGB.srgbLerp(.30F, this.color(c), 0xFF10060A) : 0xB4180A10);
			if (suya) {
				p.borde(x + 7, cy, ancho, alto, 7, 1, ARGB.srgbLerp(.5F, this.color(c), BLANCO));
			}
			p.caja(x + 9.5F, cy + 2.5F, 22, alto - 5, 5, gana ? ORO : VitrinaPropia.encendido(this.color(c)));
			RuletaPropia.centro(p, "gruesa_10", corre ? puesto + ".º" : String.valueOf(c + 1), x + 20.5F, medio, gana ? TINTA : BLANCO);
			p.texto("gruesa_10", nombre, x + 37, RuletaPropia.medio("gruesa_10", medio), gana ? ORO : CREMA);
		}
	}

	/** Lo que llevan recorrido, en pequeño. */
	private void mapa(Pintor p, float medio, float y, float[] va) {
		float w = 270, x = medio - w / 2;
		List<Integer> orden = this.mesa.orden(), mia = this.mia();
		p.caja(x - 15, y - 10, w + 38, 20, 10, 0xEC140A18);
		p.borde(x - 15, y - 10, w + 38, 20, 10, 1, 0x50FFE0C0);
		p.caja(x, y - 1, w, 2, 1, 0x60FFFFFF);
		for (int k = 0; k < 8; k++) {
			p.caja(x + w + 5 + k % 2 * 3.5F, y - 7 + k / 2 * 3.5F, 3.5F, 3.5F, 0, k % 2 == k / 2 % 2 ? 0xFFF8F4EC : 0xFF3A3038);
		}
		// El del que mira, encima de los demás y con un aro blanco.
		for (int vez = 0; vez < 2; vez++) {
			for (int k = orden.size() - 1; k >= 0; k--) {
				int c = orden.get(k);
				boolean suya = mia != null && mia.getFirst() == c;
				if (suya == (vez == 1)) {
					float r = suya ? 5.5F : 4.5F, px = x + w * Math.min(1, va[c] / 1000);
					p.caja(px - r - 1.2F, y - r - 1.2F, 2 * r + 2.4F, 2 * r + 2.4F, r + 1.2F, suya ? BLANCO : 0xFF140A18);
					p.caja(px - r, y - r, 2 * r, 2 * r, r, VitrinaPropia.encendido(this.color(c)));
				}
			}
		}
	}

	private void rotulo(Pintor p, float x, float y, String t, float entra) {
		p.girar(x, y, .7F + .3F * entra, 0);
		p.alfa = entra;
		p.contorno("gruesa_38", t, 0, 13, 2.2F, 0xE0240A14);
		p.centrado("gruesa_38", t, 0, 13, 600, ORO);
		p.alfa = 1;
		p.soltar();
	}

	/** Lo que se cuenta mientras corren y, al final, el botón para apostar en la siguiente. */
	private void sigue(Pintor p, float x, float y, float w) {
		List<Integer> mia = this.mia();
		float medio = y + BARRA / 2F;
		if (this.acaba() && Util.getMillis() - this.acabo > PODIO) {
			boolean encima = this.zona(x, y, w, BARRA, this::siguiente);
			VentanaPropia.macizo(p, x, y, w, BARRA, 0xFFFFDE7C, 0xFFF0AC36, 0xFFFFF0B8, encima ? 1 : 0, 0);
			RuletaPropia.centro(p, "gruesa_18", "Elegir para la próxima carrera", x + w / 2, medio - 1, TINTA);
			return;
		}
		VentanaPropia.hueco(p, x, y, w, BARRA);
		float izq = x + 20, der = x + w - 20;
		if (mia != null) {
			int puesto = this.mesa.orden().indexOf(mia.getFirst()) + 1;
			izq = this.suya(p, x, y, mia, this.mesa.fase() == CarreraPayload.SALIDA ? "En su cajón" : "Va " + puesto + ".º de " + this.cerdos.size(), x + w) + 22;
			der = x + w - 150;
		}
		p.centrado(p.mide("gruesa_18", this.mesa.frase()) <= der - izq ? "gruesa_18" : "gruesa_15", this.mesa.frase(), (izq + der) / 2, medio + 6, der - izq, BLANCO);
	}

	// ---- El podio ----

	private void podio(Pintor p, float x, float y, float w, float h, long hace) {
		if (hace < PODIO) {
			this.rotulo(p, x + w / 2, y + h * .58F, "¡Gana " + this.cerdos.get(this.fin.orden().getFirst()).nombre() + "!", suave(hace / 250F));
			return;
		}
		float entra = suave((hace - PODIO) / 380F), medio = x + w / 2, suelo = y + h - 26;
		p.recortar(x, y, w, h);
		p.caja(x, y, w, h, 12, ARGB.color(Math.round(224 * entra), 0xFF1C0A1E), ARGB.color(Math.round(238 * entra), 0xFF120610), false);
		int halo = Math.round(h * 1.9F);
		p.imagenDe("escena/brillo", medio - halo / 2F, suelo - h * .5F - halo / 2F, halo, halo, ARGB.color(Math.round(120 * entra), VitrinaPropia.encendido(this.color(this.fin.orden().getFirst()))));
		// Segundo, tercero y, delante, el ganador.
		for (int k : new int[] {2, 1, 0}) {
			int c = this.fin.orden().get(k);
			float cw = 148, alto = k == 0 ? 74 : k == 1 ? 52 : 36, px = medio + (k == 0 ? 0 : k == 1 ? -1 : 1) * (cw + 3), sube = suave((hace - PODIO - (2 - k) * 220) / 420F), arriba = suelo - alto * sube;
			p.caja(px - cw / 2, arriba, cw, alto * sube + 2, 0, ARGB.srgbLerp(.30F, METAL[k], 0xFF2A1018), ARGB.srgbLerp(.74F, METAL[k], 0xFF1A0A12), false);
			p.caja(px - cw / 2, arriba, cw, 5, 0, METAL[k]);
			p.caja(px - cw / 2, arriba + 5, cw, 2, 0, SOMBRA[k]);
			if (sube > .6F) {
				RuletaPropia.centro(p, k == 0 ? "gruesa_26" : "gruesa_21", k + 1 + ".º", px, arriba + 7 + (alto - 7) * .5F, BLANCO);
			}
			float lado = Math.min(k == 0 ? 150 : 112, h * (k == 0 ? .46F : .36F)), brinca = k == 0 ? Math.abs(Mth.sin(hace / 260F)) * 12 : Math.abs(Mth.sin(hace / 380F + k)) * 3;
			p.alfa = sube;
			VitrinaPropia.sombra(p, px, arriba + 3, lado * .8F);
			p.imagenDe("cerdo/entero_" + (c + 1), px - lado / 2, arriba + 9 - lado * .86F - brinca - 30 * (1 - sube), Math.round(lado), Math.round(lado), BLANCO);
			p.alfa = 1;
			String nombre = this.cerdos.get(c).nombre();
			p.centrado("gruesa_10", nombre, px, suelo + 16, cw - 8, k == 0 ? ORO : CREMA);
		}
		p.caja(x, suelo + 1, w, 1, 0, 0x40FFFFFF);
		this.confeti(p, x, y, w, h, hace - PODIO, this.color(this.fin.orden().getFirst()));
		p.sinRecortar();
		this.resultado(p, medio, y + 30, hace - PODIO);
	}

	private void resultado(Pintor p, float x, float y, long hace) {
		List<Integer> mia = this.fin.mia();
		float entra = suave((hace - 500) / 300F), k = entra * (1.5F - .5F * entra);
		String gana = this.cerdos.get(this.fin.orden().getFirst()).nombre();
		if (mia.isEmpty()) {
			this.capsula(p, x, y, k, "Gana " + gana, null, 1);
			return;
		}
		int recibe = mia.get(2), puesto = this.fin.orden().indexOf(mia.getFirst()) + 1;
		if (recibe > 0) {
			this.capsula(p, x, y, k, "¡Gana el tuyo! Recibes", "¤" + recibe, 1);
		} else {
			this.capsula(p, x, y, k, this.cerdos.get(mia.getFirst()).nombre() + " queda en el " + puesto + ".º puesto. Pierdes", "¤" + mia.get(1), -1);
		}
	}

	/** @param cuanto una cantidad, o null. @param bien 1 si se gana y -1 si se pierde */
	private void capsula(Pintor p, float x, float y, float escala, String t, String cuanto, int bien) {
		float dice = p.mide("gruesa_18", t), vale = cuanto == null ? 0 : p.mide("gruesa_18", cuanto) + 22, mide = dice + (cuanto == null ? 44 : vale + 34), medio = RuletaPropia.medio("gruesa_18", 0);
		p.girar(x, y, Math.max(.05F, escala), 0);
		p.caja(-mide / 2, -15, mide, 36, 18, 0x60000000);
		if (bien > 0) {
			p.caja(-mide / 2, -18, mide, 36, 18, 0xFFFFE79A, 0xFFF0AC36, false);
		} else {
			p.caja(-mide / 2, -18, mide, 36, 18, 0xFFB05058);
			p.caja(-mide / 2 + 1.5F, -16.5F, mide - 3, 33, 16.5F, 0xFF7A1E2C, 0xFF4E101C, false);
		}
		if (cuanto == null) {
			RuletaPropia.centro(p, "gruesa_18", t, 0, 0, TINTA);
		} else {
			p.texto("gruesa_18", t, -mide / 2 + 20, medio, bien > 0 ? TINTA : BLANCO);
			p.caja(mide / 2 - 5 - vale, -13.5F, vale, 27, 13.5F, 0xC8240A14);
			p.texto("gruesa_18", cuanto, mide / 2 - 5 - vale + 11, medio, ORO);
		}
		p.soltar();
	}

	private void confeti(Pintor p, float x, float y, float w, float h, long hace, int suyo) {
		int[] colores = {VitrinaPropia.encendido(suyo), 0xFFFFFFFF, ORO, 0xFFFF8FA8, 0xFF8FD8FF};
		for (int k = 0; k < 64; k++) {
			float azar = Mth.frac(k * .61803F), otro = Mth.frac(k * .41421F), edad = hace / 1000F - otro * 1.6F, cae = edad * (70 + 60 * azar);
			if (edad < 0 || cae > h + 12) {
				continue;
			}
			p.girar(x + w * azar + 14 * Mth.sin(edad * 2.4F + k), y - 8 + cae, 1, edad * (3 + 4 * otro) + k);
			p.caja(-2.5F, -4.5F * Math.abs(Mth.cos(edad * 5 + k)) - .6F, 5, 9 * Math.abs(Mth.cos(edad * 5 + k)) + 1.2F, 1, colores[k % colores.length]);
			p.soltar();
		}
	}
}
