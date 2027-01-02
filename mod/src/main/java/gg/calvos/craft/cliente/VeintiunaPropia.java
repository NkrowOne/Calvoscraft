package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import gg.calvos.craft.red.VeintiunaClic;
import gg.calvos.craft.red.VeintiunaPayload;
import gg.calvos.craft.red.VeintiunaPayload.Puesto;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * La Veintiuna del Casino con el modpack: el tapete, con las cartas que salen de la baraja y se giran a la vista. Lo que pasa en la mesa lo cuenta el servidor (juego/VentanaVeintiuna.java).
 * Los palos, los tocados y el dorso de las cartas los dibuja herramientas/generar_naipes.py; las fichas son las de la ruleta.
 */
public final class VeintiunaPropia extends Screen {
	/** Las cartas del crupier, entre las de los jugadores, que van por su sitio. */
	private static final int CASA = -1, TAPADA = 52, TOPE = 21;
	private static final String[] PALOS = {"pica", "corazon", "trebol", "rombo"}, VALORES = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"}, TOCADOS = {"paje", "dama", "rey"};
	/** Dónde va cada palo en las cartas del dos al diez: de izquierda a derecha y de arriba abajo, de -1 a 1. */
	private static final float[][] SITIOS = {
		{0, -1, 0, 1}, {0, -1, 0, 0, 0, 1}, {-1, -1, 1, -1, -1, 1, 1, 1}, {-1, -1, 1, -1, 0, 0, -1, 1, 1, 1}, {-1, -1, 1, -1, -1, 0, 1, 0, -1, 1, 1, 1}, {-1, -1, 1, -1, 0, -.5F, -1, 0, 1, 0, -1, 1, 1, 1},
		{-1, -1, 1, -1, 0, -.5F, -1, 0, 1, 0, 0, .5F, -1, 1, 1, 1}, {-1, -1, 1, -1, -1, -.33F, 1, -.33F, 0, 0, -1, .33F, 1, .33F, -1, 1, 1, 1}, {-1, -1, 1, -1, 0, -.66F, -1, -.33F, 1, -.33F, -1, .33F, 1, .33F, 0, .66F, -1, 1, 1, 1}
	};
	private static final int CABECERA = 54, MARGEN = 14, BARRA = 66, ENTRE = 10;
	/** Lo que mide una carta, y lo que tarda en llegar desde la baraja y en girarse, en milisegundos. */
	private static final float ANCHA = 66, ALTA = 94, LLEGA = 360, GIRA = 300;
	private static final float ESPERA = 240, DECIDE = 500;

	private static final int ROJO = 0xFFC4202E, NEGRO = 0xFF20222E, BLANCO = 0xFFFFFFFF, CREMA = 0xFFF6EFE2, SUAVE = 0xFFD9BEB4, HILO = 0xFFECBE60, ORO = 0xFFFFD66E, TINTA = 0xFF3E2608, VERDE = 0xFF8FE3A4, CORAL = 0xFFFF9C94;

	private record Zona(float x, float y, float w, float h, Runnable que) {
	}

	/** Una carta que ya está en la mesa: cuándo salió de la baraja y cuándo se destapó. */
	private static final class Naipe {
		private final long sale;
		private int cual;
		private long gira;

		private Naipe(int cual, long sale) {
			this.cual = cual;
			this.sale = sale;
		}
	}

	private static int elegida;

	private VeintiunaPayload mesa;
	private long llega = Util.getMillis(), avisado, termina, pedido;
	private String aviso = "";
	private boolean mano;
	private final Map<Integer, List<Naipe>> naipes = new HashMap<>();
	private final List<Zona> zonas = new ArrayList<>();
	private float unidad = 1, ratonX, ratonY, x0, y0, tx, ty, tw, th;
	private int w, h;

	private VeintiunaPropia(VeintiunaPayload mesa) {
		super(Component.literal("Veintiuna"));
		this.mesa = mesa;
		this.repasar(true);
	}

	// ---- Lo que cuenta el servidor ----

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(VeintiunaPayload.TYPE, VeintiunaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(VeintiunaClic.TYPE, VeintiunaClic.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(VeintiunaPayload.TYPE, (m, contexto) -> recibir(m));
	}

	private static void recibir(VeintiunaPayload m) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof VeintiunaPropia v) {
			// Si llega dos veces que se abra, sigue la que hay: al cambiarla por otra, se le diría al servidor que se ha cerrado.
			if (m.que() == VeintiunaPayload.CIERRA) {
				v.onClose();
			} else {
				v.poner(m);
			}
		} else if (m.que() == VeintiunaPayload.ABRE) {
			mc.gui.setScreen(new VeintiunaPropia(m));
		}
	}

	private void poner(VeintiunaPayload m) {
		boolean acaba = m.fase() == VeintiunaPayload.RESULTADO && this.mesa.fase() != m.fase();
		this.mesa = m;
		this.llega = Util.getMillis();
		this.pedido = 0;
		if (!m.aviso().isEmpty()) {
			this.aviso = m.aviso();
			this.avisado = this.llega;
		}
		this.repasar(false);
		if (acaba) {
			// El resultado espera a que se vea la última carta.
			this.termina = this.naipes.values().stream().flatMap(List::stream).mapToLong(n -> n.gira > 0 ? n.gira + (long) GIRA : n.sale == 0 ? 0 : n.sale + (long) (LLEGA * .55F + GIRA)).reduce(this.llega, Math::max) + 120;
		}
	}

	/** Las cartas que no estaban salen ahora de la baraja, y las que estaban tapadas y ya no, se giran. @param ya si acaba de abrirse: las que hay, en su sitio */
	private void repasar(boolean ya) {
		long ahora = ya ? 0 : Util.getMillis();
		Map<Integer, List<Integer>> hay = new HashMap<>();
		hay.put(CASA, this.mesa.casa());
		this.mesa.mesa().forEach(q -> hay.put(q.sitio(), q.cartas()));
		this.naipes.keySet().retainAll(hay.keySet());
		hay.forEach((de, cartas) -> {
			List<Naipe> l = this.naipes.computeIfAbsent(de, q -> new ArrayList<>());
			if (cartas.size() < l.size()) {
				l.clear();
			}
			for (int k = 0; k < cartas.size(); k++) {
				if (k == l.size()) {
					l.add(new Naipe(cartas.get(k), ahora));
				} else if (l.get(k).cual != cartas.get(k)) {
					l.get(k).gira = l.get(k).cual == TAPADA ? ahora : 0;
					l.get(k).cual = cartas.get(k);
				}
			}
		});
	}

	private Puesto mio() {
		return this.minecraft.player == null ? null : this.mesa.mesa().stream().filter(q -> q.id().equals(this.minecraft.player.getUUID())).findFirst().orElse(null);
	}

	private boolean puede(int que) {
		return (this.mesa.puede() & que) != 0;
	}

	/** Los tics que quedan para apostar o para decidir. */
	private float tics() {
		return Math.max(0, this.mesa.tics() - (Util.getMillis() - this.llega) / 50F);
	}

	private static int suma(List<Integer> cartas) {
		int n = 0;
		boolean as = false;
		for (int c : cartas) {
			if (c != TAPADA) {
				n += Math.min(10, c % 13 + 1);
				as |= c % 13 == 0;
			}
		}
		return as && n + 10 <= TOPE ? n + 10 : n;
	}

	// ---- Lo que se hace ----

	/** Hasta que conteste el servidor, no se vuelve a pedir nada; si no contesta, un segundo. */
	private boolean espera() {
		return Util.getMillis() - this.pedido < 1000;
	}

	private void pedir(int que) {
		if (!this.espera()) {
			this.pedido = Util.getMillis();
			this.aviso = "";
			ClientPlayNetworking.send(new VeintiunaClic(que, RuletaPropia.FICHAS[elegida]));
		}
	}

	@Override
	public void removed() {
		if (ClientPlayNetworking.canSend(VeintiunaClic.TYPE)) {
			ClientPlayNetworking.send(new VeintiunaClic(VeintiunaClic.CIERRA, 0));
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
		int ficha = e.key() - InputConstants.KEY_1;
		if (ficha >= 0 && ficha < RuletaPropia.FICHAS.length && this.puede(VeintiunaPayload.APOSTAR)) {
			elegida = ficha;
		} else if (Campo.intro(e) && this.puede(VeintiunaPayload.APOSTAR)) {
			this.pedir(VeintiunaClic.APUESTA);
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
		this.tx = MARGEN;
		this.ty = CABECERA + 12;
		this.tw = this.w - 2 * MARGEN;
		this.th = this.h - CABECERA - 12 - ENTRE - BARRA - MARGEN;
		this.tapete(p);
		this.barra(p, MARGEN, this.h - MARGEN - BARRA, this.tw);
		p.soltar();
		p.fin();
		if (this.mano) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	private void cabecera(Pintor p) {
		VentanaPropia.cabecera(p, 0, 0, this.w, CABECERA, "feria_c", 420, CABECERA);
		VentanaPropia.bajoCabecera(p, 0, CABECERA, this.w);
		p.figura("veintiuna", 10, -8, 64);
		p.texto("gruesa_21", "Veintiuna", 84, RuletaPropia.medio("gruesa_21", 20), BLANCO);
		boolean avisa = !this.aviso.isEmpty() && Util.getMillis() - this.avisado < 5000;
		float mide = Monedas.todo(this.mesa.saldo(), 15) + 24;
		p.desde("fina_12", avisa ? this.aviso : this.mesa.crupier() + ": «" + this.mesa.frase() + "»", 85, RuletaPropia.medio("fina_12", 39), this.w - 150 - mide, avisa ? CORAL : VentanaPropia.ACOMPANA);
		p.caja(this.w - 50 - mide, 13, mide, 28, 14, 0xD8240A14);
		Monedas.pintar(p, this.mesa.saldo(), this.w - 62, 34.5F, 15, 0);
		MapaPropio.cerrar(p, this.w - 41, 13, this.zona(this.w - 41, 13, 28, 28, this::onClose));
	}

	// ---- El tapete ----

	private void tapete(Pintor p) {
		float medio = this.tx + this.tw / 2;
		p.caja(this.tx, this.ty, this.tw, this.th, 14, HILO);
		p.caja(this.tx + 1.5F, this.ty + 1.5F, this.tw - 3, this.th - 3, 13, 0xFF1C7A52, 0xFF0A3A28, false);
		p.recortar(this.tx + 2, this.ty + 2, this.tw - 4, this.th - 4);
		int luz = Math.round(this.tw * .95F);
		p.imagenDe("escena/brillo", medio - luz / 2F, this.ty + this.th * .5F - luz / 2F, luz, luz, 0x463BE09A);
		Puesto mio = this.mio();
		boolean acaba = this.mesa.fase() == VeintiunaPayload.RESULTADO;
		float queda = acaba ? Mth.clamp((Util.getMillis() - this.termina) / 300F, 0, 1) : 0;
		this.letrero(p, medio, mio == null ? 0 : queda);
		p.sinRecortar();
		this.baraja(p);
		this.reloj(p);
		List<Integer> casa = this.mesa.casa();
		float suyaY = this.ty + 14 + ALTA * .42F, miaY = this.ty + this.th - 12 - ALTA / 2;
		if (casa.isEmpty()) {
			this.hueco(p, medio, suyaY, .84F);
		}
		// Gana quien se lleva la apuesta: sus cartas se levantan con luz, y las otras se apagan.
		int gana = !acaba || mio == null || queda == 0 ? 0 : Integer.compare(mio.recibe(), mio.apuesta());
		float fin = this.mano(p, CASA, medio, suyaY, .84F, 36, -gana, queda);
		this.total(p, CASA, fin + 24, suyaY, false);
		this.otros(p, mio);
		if (mio == null) {
			this.hueco(p, medio, miaY, 1);
			return;
		}
		this.apuesta(p, medio - 152, miaY, mio, queda);
		if (mio.cartas().isEmpty()) {
			this.hueco(p, medio, miaY, 1);
		}
		fin = this.mano(p, mio.sitio(), medio, miaY, 1, 40, gana, queda);
		this.total(p, mio.sitio(), fin + 28, miaY, true);
		if (queda > 0 && mio.recibe() >= 0) {
			this.resultado(p, medio, this.ty + this.th * .5F + 4, mio, queda);
		}
	}

	/** Lo que se lee pintado en el tapete, en arco (herramientas/generar_naipes.py). Se aparta cuando sale el resultado. */
	private void letrero(Pintor p, float medio, float queda) {
		p.alfa = 1 - queda;
		p.imagenDe("naipe/letrero", medio - 192, this.ty + this.th * .5F + 2 - 52, 384, 84, BLANCO);
		p.alfa = 1;
	}

	/** Dónde irán unas cartas. */
	private void hueco(Pintor p, float x, float y, float escala) {
		float aw = ANCHA * escala, ah = ALTA * escala;
		for (int k = 0; k < 2; k++) {
			float cx = x - aw - 4 + k * (aw + 8);
			p.caja(cx, y - ah / 2, aw, ah, 8, 0x1C000000);
			p.borde(cx, y - ah / 2, aw, ah, 8, 1, 0x40ECBE60);
		}
	}

	private float[] mazo() {
		return new float[] {this.tx + this.tw - 62, this.ty + 62};
	}

	private void baraja(Pintor p) {
		float[] m = this.mazo();
		for (int k = 5; k >= 0; k--) {
			p.girar(m[0] + k * .5F, m[1] + k * 1.6F, .84F, -.14F);
			p.caja(-ANCHA / 2 - 1, -ALTA / 2 + 1, ANCHA + 2, ALTA + 2, 8, 0x50000000);
			p.imagenDe("naipe/dorso", -ANCHA / 2, -ALTA / 2, (int) ANCHA, (int) ALTA, k == 0 ? BLANCO : 0xFFC8C0B8);
			p.soltar();
		}
	}

	/** Lo que queda para apostar o para decidir. */
	private void reloj(Pintor p) {
		int fase = this.mesa.fase();
		boolean apuestas = fase == VeintiunaPayload.APUESTAS, turno = fase == VeintiunaPayload.TURNO;
		float x = this.tx + 62, y = this.ty + 50;
		if (!apuestas && !turno) {
			return;
		}
		float quedan = this.tics();
		int s = Mth.ceil(quedan / 20), color = turno && s <= 5 ? CORAL : ORO;
		p.caja(x - 26, y - 26, 52, 52, 26, 0x50000000);
		RuletaPropia.anillo(p, x, y, 24, 1, 0x60000000);
		RuletaPropia.anillo(p, x, y, 24, Mth.clamp(quedan / (apuestas ? ESPERA : DECIDE), 0, 1), color);
		RuletaPropia.centro(p, "gruesa_21", String.valueOf(s), x, y, BLANCO);
		RuletaPropia.centro(p, "gruesa_10", apuestas ? "para apostar" : "para decidir", x, y + 38, CREMA);
	}

	private static float suave(float u) {
		u = Mth.clamp(u, 0, 1);
		return 1 - (1 - u) * (1 - u) * (1 - u);
	}

	/** Cuánto se ha girado una carta: de 0, boca abajo, a 1, a la vista. */
	private static float abre(Naipe n, long ahora) {
		return Mth.clamp(n.cual == TAPADA ? 0 : n.gira > 0 ? (ahora - n.gira) / GIRA : n.sale == 0 ? 1 : (ahora - n.sale - LLEGA * .55F) / GIRA, 0, 1);
	}

	/** Una mano entera, centrada ahí. @param paso lo que asoma de cada carta. @param gana 1 si gana, -1 si pierde y 0 si aún no se sabe. @return dónde acaba la última */
	private float mano(Pintor p, int de, float medio, float y, float escala, float paso, int gana, float queda) {
		List<Naipe> l = this.naipes.getOrDefault(de, List.of());
		if (l.isEmpty()) {
			return medio;
		}
		long ahora = Util.getMillis();
		float[] m = this.mazo();
		float ancha = ANCHA * escala;
		paso = l.size() == 2 ? ancha + 6 : Math.min(paso * escala + 6, (this.tw * .36F - ancha) / (l.size() - 1));
		float x = medio - (ancha + paso * (l.size() - 1)) / 2 + ancha / 2;
		if (gana > 0) {
			int w = Math.round((ancha + paso * (l.size() - 1)) * 2.1F), h = Math.round(ALTA * escala * 2.3F);
			p.imagenDe("escena/brillo", medio - w / 2F, y - h / 2F, w, h, ARGB.color(Math.round(200 * queda), 0xFFE7A0));
		}
		for (int k = 0; k < l.size(); k++) {
			Naipe n = l.get(k);
			float va = n.sale == 0 ? 1 : suave((ahora - n.sale) / LLEGA);
			float cx = Mth.lerp(va, m[0], x + k * paso), cy = Mth.lerp(va, m[1], y) - 26 * Mth.sin(va * Mth.PI), sube = gana > 0 ? queda * (4 + 2.5F * Mth.sin(ahora % 100_000 / 260F + k * .7F)) : 0;
			this.naipe(p, n.cual, cx, cy - sube, escala * (1 + .10F * Mth.sin(va * Mth.PI)), (1 - va) * -.9F + (l.size() > 2 ? (k - (l.size() - 1) / 2F) * .035F : 0), abre(n, ahora), gana < 0 ? queda : 0);
		}
		return x + (l.size() - 1) * paso + ancha / 2;
	}

	/** @param abre de 0, boca abajo, a 1, a la vista. @param apaga de 0, encendida, a 1, apagada */
	private void naipe(Pintor p, int cual, float x, float y, float escala, float giro, float abre, float apaga) {
		float estrecha = Math.max(.03F, Math.abs(Mth.cos(abre * Mth.PI)));
		p.girar(x, y, escala, giro);
		p.estrechar(estrecha);
		float w = ANCHA, h = ALTA;
		p.caja(-w / 2 - 1, -h / 2 + 2, w + 3, h + 2, 8, 0x48000000);
		if (abre < .5F || cual == TAPADA) {
			p.imagenDe("naipe/dorso", -w / 2, -h / 2, (int) w, (int) h, BLANCO);
			p.soltar();
			return;
		}
		int palo = cual / 13, valor = cual % 13, color = palo % 2 == 1 ? ROJO : NEGRO;
		String imagen = "naipe/" + PALOS[palo];
		p.caja(-w / 2, -h / 2, w, h, 7, 0xFFFFFEFA, 0xFFEFE8DA, false);
		p.borde(-w / 2, -h / 2, w, h, 7, 1, 0x40201810);
		for (int lado = 0; lado < 2; lado++) {
			p.girar(0, 0, 1, lado * Mth.PI);
			RuletaPropia.centro(p, valor == 9 ? "gruesa_13" : "gruesa_15", VALORES[valor], -w / 2 + 9.5F, -h / 2 + 11, color);
			p.imagenDe(imagen, -w / 2 + 4.5F, -h / 2 + 19, 10, color);
			p.soltar();
		}
		if (valor == 0) {
			p.imagenDe(imagen, -19, -19, 38, color);
		} else if (valor < 10) {
			float[] s = SITIOS[valor - 1];
			for (int k = 0; k < s.length; k += 2) {
				p.girar(s[k] * 11.5F, s[k + 1] * 31, 1, s[k + 1] > 0 ? Mth.PI : 0);
				p.imagenDe(imagen, -6.5F, -6.5F, 13, color);
				p.soltar();
			}
		} else {
			p.caja(-17, -34, 34, 68, 5, ARGB.color(26, color));
			p.borde(-17, -34, 34, 68, 5, 1, ARGB.color(110, color));
			p.imagenDe("naipe/" + TOCADOS[valor - 10], -14, -32, 28, palo % 2 == 1 ? 0xFFD9962C : 0xFFC98A26);
			RuletaPropia.centro(p, "gruesa_26", VALORES[valor], 0, 7, color);
			p.imagenDe(imagen, -6, 19, 12, color);
		}
		if (apaga > 0) {
			p.caja(-w / 2, -h / 2, w, h, 7, ARGB.color(Math.round(125 * apaga), 0x06281C));
		}
		p.soltar();
	}

	/** Lo que suman las cartas de una mano que ya se ven, en un círculo. */
	private void total(Pintor p, int de, float x, float y, boolean mia) {
		long ahora = Util.getMillis();
		List<Integer> vistas = this.naipes.getOrDefault(de, List.of()).stream().filter(q -> abre(q, ahora) >= .5F).map(q -> q.cual).toList();
		if (vistas.isEmpty()) {
			return;
		}
		int n = suma(vistas);
		float r = mia ? 21 : 17;
		boolean pasa = n > TOPE, justo = n == TOPE;
		p.caja(x - r, y - r + 2, 2 * r, 2 * r, r, 0x50000000);
		p.caja(x - r, y - r, 2 * r, 2 * r, r, pasa ? 0xFFFF8A80 : justo ? 0xFFFFF0B8 : 0xFF4B8F72);
		p.caja(x - r + 1.5F, y - r + 1.5F, 2 * r - 3, 2 * r - 3, r - 1.5F, pasa ? 0xFFC8323C : justo ? 0xFFFFD45E : 0xFF0E3E2C, pasa ? 0xFF8E1A28 : justo ? 0xFFE8A030 : 0xFF082A1E, false);
		RuletaPropia.centro(p, mia ? "gruesa_21" : "gruesa_18", String.valueOf(n), x, y, justo ? TINTA : BLANCO);
	}

	/** La ficha que hay en juego. Al ganar se lleva otra igual; al perder, se retira. */
	private void apuesta(Pintor p, float x, float y, Puesto q, float queda) {
		RuletaPropia.anillo(p, x, y - 6, 27, 1, 0x50ECBE60);
		int gana = q.recibe() - q.apuesta();
		boolean pierde = q.recibe() == 0;
		p.alfa = pierde ? 1 - queda : 1;
		RuletaPropia.ficha(p, x, y - 6 - (pierde ? 60 * queda : 0), 42, q.apuesta(), 0);
		p.alfa = 1;
		if (gana > 0 && q.recibe() > 0) {
			p.alfa = queda;
			RuletaPropia.ficha(p, x - 34 * queda, y - 6 - 60 * (1 - queda), 42, gana, 0);
			p.alfa = 1;
		}
		RuletaPropia.centro(p, "gruesa_10", "Tu apuesta", x, y + 32, CREMA);
	}

	private void resultado(Pintor p, float x, float y, Puesto q, float queda) {
		int gana = q.recibe() - q.apuesta();
		String t = gana > 0 ? "Ganas" : gana == 0 ? "Empate: recuperas ¤" + q.apuesta() : "Pierdes ¤" + q.apuesta(), premio = "¤" + gana;
		float dice = p.mide("gruesa_21", t), vale = gana > 0 ? p.mide("gruesa_21", premio) + 22 : 0, mide = dice + (gana > 0 ? vale + 34 : 44), k = queda * (1.5F - .5F * queda);
		if (gana > 0) {
			int halo = Math.round(mide * 1.5F);
			p.imagenDe("escena/brillo", x - halo / 2F, y - halo * .25F, halo, halo / 2, ARGB.color(Math.round(170 * queda), 0xFFD66E));
		}
		p.girar(x, y, Math.max(.05F, k), 0);
		p.caja(-mide / 2, -17, mide, 38, 19, 0x60000000);
		if (gana > 0) {
			p.caja(-mide / 2, -19, mide, 38, 19, 0xFFFFE79A, 0xFFF0AC36, false);
		} else {
			p.caja(-mide / 2, -19, mide, 38, 19, gana == 0 ? 0xFF7FB79C : 0xFFB05058);
			p.caja(-mide / 2 + 1.5F, -17.5F, mide - 3, 35, 17.5F, gana == 0 ? 0xFF20604A : 0xFF7A1E2C, gana == 0 ? 0xFF123E30 : 0xFF4E101C, false);
		}
		if (gana > 0) {
			// Lo que gana, en su hueco oscuro, para que la moneda se vea encendida.
			float medio = RuletaPropia.medio("gruesa_21", 0);
			p.texto("gruesa_21", t, -mide / 2 + 20, medio, TINTA);
			p.caja(mide / 2 - 5 - vale, -14.5F, vale, 29, 14.5F, 0xC8240A14);
			p.texto("gruesa_21", premio, mide / 2 - 5 - vale + 11, medio, ORO);
		} else {
			RuletaPropia.centro(p, "gruesa_21", t, 0, 0, BLANCO);
		}
		p.soltar();
	}

	/** Los demás de la mesa, a los lados. */
	private void otros(Pintor p, Puesto mio) {
		List<Puesto> l = this.mesa.mesa().stream().filter(q -> q != mio).limit(4).toList();
		float cw = Math.min(172, this.tw * .225F), ch = 62;
		for (int k = 0; k < l.size(); k++) {
			Puesto q = l.get(k);
			float x = k % 2 == 0 ? this.tx + this.tw - 10 - cw : this.tx + 10, y = this.ty + this.th - 10 - ch - k / 2 * (ch + 6);
			p.caja(x, y, cw, ch, 9, 0x58041C14);
			p.borde(x, y, cw, ch, 9, 1, q.recibe() > q.apuesta() ? ORO : 0x38FFFFFF);
			var conexion = this.minecraft.getConnection();
			var info = conexion == null ? null : conexion.getPlayerInfo(q.id());
			p.cara((info != null ? info.getSkin() : DefaultPlayerSkin.get(q.id())).body().texturePath(), info == null || info.showHat(), x + 7, y + 7, 16, 3, 0);
			int gana = q.recibe() - q.apuesta(), suma = suma(q.cartas());
			String dice = q.recibe() < 0 ? "¤" + q.apuesta() : gana > 0 ? "+¤" + gana : gana == 0 ? "Empata" : "Pierde";
			float mide = p.mide("gruesa_10", dice);
			p.desde("gruesa_10", q.nombre(), x + 28, y + 18.5F, cw - mide - 42, CREMA);
			p.texto("gruesa_10", dice, x + cw - 8 - mide, y + 18.5F, q.recibe() == 0 ? CORAL : ORO);
			if (q.cartas().isEmpty()) {
				p.texto("fina_10", "Ha apostado", x + 9, y + 45, SUAVE);
				continue;
			}
			float cabe = cw - 50, paso = Math.min(20, (cabe - 25) / Math.max(1, q.cartas().size() - 1));
			List<Naipe> suyas = this.naipes.getOrDefault(q.sitio(), List.of());
			for (int c = 0; c < suyas.size(); c++) {
				chica(p, suyas.get(c).cual, x + 8 + c * paso, y + 27);
			}
			p.texto("gruesa_18", String.valueOf(suma), x + cw - 10 - p.mide("gruesa_18", String.valueOf(suma)), y + 50, suma > TOPE ? CORAL : suma == TOPE ? ORO : q.hecho() ? VERDE : BLANCO);
		}
	}

	/** Una carta pequeña: su valor y su palo. */
	private static void chica(Pintor p, int cual, float x, float y) {
		int palo = cual / 13 % 4, color = palo % 2 == 1 ? ROJO : NEGRO;
		p.caja(x - .5F, y + 1, 25, 30, 4, 0x50000000);
		p.caja(x, y, 24, 29, 4, 0xFFFFFEFA, 0xFFEFE8DA, false);
		p.borde(x, y, 24, 29, 4, 1, 0x38201810);
		RuletaPropia.centro(p, "gruesa_10", VALORES[cual % 13], x + 8, y + 8, color);
		p.imagenDe("naipe/" + PALOS[palo], x + 9, y + 13, 13, color);
	}

	// ---- Lo que se puede hacer ----

	private void barra(Pintor p, float x, float y, float w) {
		Puesto mio = this.mio();
		if (this.puede(VeintiunaPayload.DECIDIR)) {
			boolean dobla = this.puede(VeintiunaPayload.DOBLAR);
			float uno = (w - ENTRE * (dobla ? 2 : 1)) / (dobla ? 3 : 2);
			this.boton(p, x, y, uno, "Plantarse", null, 0xFFA83644, 0xFF701E2C, 0xFFDE807E, CREMA, VeintiunaClic.PLANTA);
			this.boton(p, x + uno + ENTRE, y, uno, "Pedir otra carta", null, 0xFFFFDE7C, 0xFFF0AC36, 0xFFFFF0B8, TINTA, VeintiunaClic.PIDE);
			if (dobla) {
				this.boton(p, x + 2 * (uno + ENTRE), y, uno, "Doblar", "¤" + mio.apuesta(), 0xFF3C9A6C, 0xFF1E6244, 0xFF8FDCB4, CREMA, VeintiunaClic.DOBLA);
			}
			return;
		}
		if (!this.puede(VeintiunaPayload.APOSTAR)) {
			VentanaPropia.hueco(p, x, y, w, BARRA);
			int fase = this.mesa.fase();
			String t = mio == null ? "Espera a la próxima ronda" : fase == VeintiunaPayload.APUESTAS ? "Apuesta hecha. Enseguida se reparte" : fase == VeintiunaPayload.REPARTO ? "Repartiendo" : fase == VeintiunaPayload.TURNO ? "Esperando a los demás" : fase == VeintiunaPayload.CRUPIER ? "Juega el crupier" : "Enseguida empieza otra ronda";
			RuletaPropia.centro(p, "gruesa_15", t, x + w / 2, y + BARRA / 2F, SUAVE);
			return;
		}
		float cada = 68;
		for (int i = 0; i < RuletaPropia.FICHAS.length; i++) {
			int cual = i;
			float cx = x + cada * i, medio = cx + (cada - 6) / 2;
			boolean encima = this.zona(cx, y, cada - 6, BARRA, () -> elegida = cual), suya = i == elegida;
			if (suya) {
				p.caja(cx, y, cada - 6, BARRA, 12, 0xFFB04352, 0xFF6E2432, false);
			} else {
				p.caja(cx, y, cada - 6, BARRA, 12, encima ? 0x70000000 : 0x46000000);
			}
			RuletaPropia.ficha(p, medio, y + BARRA / 2F - (suya ? 1 : 0), suya ? 50 : encima ? 44 : 41, RuletaPropia.FICHAS[i], RuletaPropia.FICHAS[i]);
		}
		float bx = x + 4 * cada + 4, bw = w - 4 * cada - 4;
		int cuanto = RuletaPropia.FICHAS[elegida], faltan = cuanto - this.mesa.saldo();
		if (faltan > 0) {
			VentanaPropia.macizo(p, bx, y, bw, BARRA, 0xFF5A4248, 0xFF402C32, 0xFF7A6066, 0, 0);
			RuletaPropia.centro(p, "gruesa_18", "Te faltan ¤" + faltan, bx + bw / 2, y + BARRA / 2F, CORAL);
		} else {
			this.boton(p, bx, y, bw, mio == null ? "Apostar" : "Jugar otra vez", "¤" + cuanto, 0xFFFFDE7C, 0xFFF0AC36, 0xFFFFF0B8, TINTA, VeintiunaClic.APUESTA);
		}
	}

	/** @param precio lo que se paga, o null */
	private void boton(Pintor p, float x, float y, float w, String t, String precio, int arriba, int abajo, int filo, int tinta, int que) {
		boolean encima = this.zona(x, y, w, BARRA, () -> this.pedir(que));
		VentanaPropia.macizo(p, x, y, w, BARRA, arriba, abajo, filo, encima && !this.espera() ? 1 : 0, 0);
		float medio = x + w / 2, alto = y + BARRA / 2F - 1;
		if (precio == null) {
			RuletaPropia.centro(p, "gruesa_18", t, medio, alto, tinta);
			return;
		}
		// El precio, en su hueco oscuro, para que la moneda se vea encendida.
		float dice = p.mide("gruesa_18", t), vale = p.mide("gruesa_18", precio) + 20, dx = medio - (dice + 12 + vale) / 2;
		p.texto("gruesa_18", t, dx, RuletaPropia.medio("gruesa_18", alto), tinta);
		p.caja(dx + dice + 12, alto - 15, vale, 30, 15, 0xC8240A14);
		p.texto("gruesa_18", precio, dx + dice + 22, RuletaPropia.medio("gruesa_18", alto), ORO);
	}
}
