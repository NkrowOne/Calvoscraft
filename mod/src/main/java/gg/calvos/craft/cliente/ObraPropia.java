package gg.calvos.craft.cliente;

import gg.calvos.craft.Precio;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Texto;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.AABB;

/**
 * Una de las estatuas de la ciudad (juego/MenuMonedas.java): a la izquierda, la obra en 3D tal como está ahora y, debajo, sus fases; señalar una enseña cómo quedará. A la derecha, lo que se ha reunido, lo que lleva puesto el jugador, los premios y cuánto aportar.
 */
final class ObraPropia extends MenuPropio {
	private static final float FASE = 38, PROGRESO = 58, SUYO = 62, MECENAS = 50, IMPORTE = 30, BOTON = 38, ENTRE = 8;
	/** Lo que mide una obra, de lado a lado en diagonal y de alto, en bloques de su modelo (herramientas/generar_monumento.py). */
	private static final float LADO = 3.5F, ALTO = 3.15F;
	/** Desde qué fase cada estatua tiene su propio modelo: antes solo se ven la obra y el pedestal. */
	private static final int PEDESTAL = 3;
	private static final int LLUEVE = 1300, ESTRENA = 1500;
	private static final float CABECEO = 15;

	/** Lo elegido, y lo que se vio la última vez, para que la barra suba desde ahí. Cada vez que el servidor contesta la ventana es otra. */
	private static int cual;
	private static String vista;
	private static int vistaFase, vistoSuyo;
	private static float vistaBarra;
	private static long llueve, estrena;

	private final int fase, fases, color, caro;
	private final String estado;
	private final int[] importes;
	private final Figura[] figuras;
	private List<Boton> premios, mecenas;
	private Boton[] pasos, ofrece;
	private Boton aportar, ver, anterior, siguiente;
	/** La fase que se ha dejado puesta con un clic, o -1. */
	private int fija = -1;
	private float barra, lleno, bloque;

	ObraPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.fase = this.cuanto("fase");
		this.fases = this.cuanto("fases");
		this.color = ARGB.opaque(this.cuanto("color"));
		this.caro = this.cuanto("caro");
		this.estado = this.hay("desde") ? "ANTES" : this.hay("meta") ? "ABIERTA" : "FIN";
		this.importes = this.hay("importes") ? Arrays.stream(marcas.get("importes").split("/")).mapToInt(Integer::parseInt).toArray() : new int[0];
		this.figuras = new Figura[this.fases + 1];
		this.lleno = this.estado.equals("FIN") ? 1 : this.estado.equals("ANTES") ? 0 : this.cuanto("lleva") / (float) Math.max(1, this.cuanto("meta"));
		boolean misma = this.sigue && marcas.get("obra").equals(vista);
		if (misma) {
			this.barra = vistaFase == this.fase ? vistaBarra : 0;
			long ahora = Util.getMillis();
			llueve = this.cuanto("suyo") > vistoSuyo ? ahora : llueve;
			estrena = this.fase > vistaFase ? ahora : estrena;
		} else {
			llueve = estrena = 0;
			if (!this.sigue) {
				cual = 0;
			}
		}
		vista = marcas.get("obra");
		vistaFase = this.fase;
		vistoSuyo = this.cuanto("suyo");
		cual = Math.min(cual, Math.max(0, this.importes.length - 1));
	}

	private void preparar() {
		if (this.ver != null) {
			return;
		}
		this.premios = this.piezas().stream().filter(b -> b.marcas.containsKey("premio")).toList();
		this.mecenas = this.piezas().stream().filter(b -> b.marcas.containsKey("mecenas")).toList();
		this.pasos = new Boton[this.fases];
		for (int k = 0; k < this.fases; k++) {
			int n = k + 1;
			this.pasos[k] = this.nuevo("Fase " + n, () -> this.fija = this.fija == n ? -1 : n);
		}
		this.ofrece = new Boton[this.importes.length];
		for (int k = 0; k < this.importes.length; k++) {
			int n = k;
			this.ofrece[k] = this.nuevo("Aportar " + this.importes[k], () -> {
				cual = n;
				this.seguro = false;
			});
		}
		this.aportar = this.nuevo("Aportar", () -> {
			if (this.importes[cual] >= this.caro && !this.seguro && this.marcas.get("a" + cual).startsWith("ORO")) {
				this.seguro = true;
			} else {
				this.tocar("aportar", cual);
			}
		});
		this.ver = this.nuevo("Mis premios", () -> this.tocar("premios", 0));
		this.anterior = this.hay("anterior") ? this.nuevo("La anterior", () -> this.tocar("anterior", 0)) : null;
		this.siguiente = this.hay("siguiente") ? this.nuevo("La siguiente", () -> this.tocar("siguiente", 0)) : null;
		this.elegida = this.premios.getFirst();
	}

	@Override
	boolean es(Boton b) {
		return this.ofrece != null && cual < this.ofrece.length && b == this.ofrece[cual] || this.pasos != null && this.mirada() > 0 && b == this.pasos[this.mirada() - 1];
	}

	/** Un premio lleva a los suyos, con ese delante. */
	@Override
	boolean alPulsar(Boton b) {
		if (b.marcas.containsKey("premio")) {
			this.tocar(b.marcas.get("pieza"), 0);
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, VitrinaPropia.ANCHO), h = Math.min(p.alto - 24, VitrinaPropia.ALTO), izq = Math.clamp(Math.round(w * .46F), 340, 410);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "ciudad_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "estatuas", this.marcas.get("titulo"), this.marcas.get("saluda"), x, y, w, salida);
		this.girar();
		this.escenario(p, x + M, arriba, izq, alto - FASE - ENTRE);
		this.fases(p, x + M, arriba + alto - FASE, izq);
		boolean abierta = this.estado.equals("ABIERTA");
		float pie = abierta ? IMPORTE + 7 + BOTON : BOTON, libre = alto - PROGRESO - SUYO - MECENAS - pie - 4 * ENTRE, ly = arriba;
		this.progreso(p, dx, ly, dw);
		ly += PROGRESO + ENTRE;
		this.suyo(p, dx, ly, dw);
		ly += SUYO + ENTRE;
		this.premios(p, dx, ly, dw, libre);
		ly += libre + ENTRE;
		this.mecenas(p, dx, ly, dw);
		ly += MECENAS + ENTRE;
		if (abierta) {
			float an = (dw - 7 * (this.importes.length - 1)) / this.importes.length;
			for (int k = 0; k < this.importes.length; k++) {
				this.importe(p, k, dx + k * (an + 7), ly, an);
			}
			if (this.seguro) {
				this.macizo(p, this.aportar, Color.VERDE, Precio.boton(CONFIRMA, "¤" + Texto.numero(this.importes[cual])), dx, ly + IMPORTE + 7, dw, BOTON);
			} else {
				this.accion(p, this.aportar, this.marcas.get("a" + cual), dx, ly + IMPORTE + 7, dw, BOTON);
			}
		} else {
			this.macizo(p, this.ver, Color.ORO, "Ver mis premios", dx, ly, dw, BOTON);
		}
		return new float[] {x, y, w, h};
	}

	// ---- La estatua ----

	/** La fase que se mira: la que se señala, la que se ha dejado puesta o, con 0, la de ahora. */
	private int mirada() {
		for (int k = 0; k < this.pasos.length; k++) {
			if (this.encima(this.pasos[k])) {
				return k + 1 == this.fase ? 0 : k + 1;
			}
		}
		return Math.max(0, this.fija);
	}

	private Figura figura(int n) {
		if (this.figuras[n] == null) {
			this.figuras[n] = new Figura(objeto("monumento/" + (n < PEDESTAL ? "fase" : this.marcas.get("obra")) + n));
		}
		return this.figuras[n];
	}

	private void escenario(Pintor p, float x, float y, float w, float h) {
		this.escena = new float[] {x, y, w, h};
		int mira = this.mirada(), n = mira > 0 ? mira : this.fase, luz = this.luz(mira > this.fase ? 0xFF58B8FF : this.color);
		boolean plano = mira > this.fase;
		Figura f = this.figura(n);
		AABB m = f.medidas;
		// La grúa puede salirse por arriba; la estatua con cabeza, no: se ve entera, por debajo del rótulo.
		AABB toda = n > PEDESTAL ? this.figura(this.fases).medidas : null;
		float cabe = Math.min((w - 16) / LADO, toda != null ? (h - 70) / (float) (toda.maxY - toda.minY + .3) : (h - 52) / ALTO);
		this.bloque = this.bloque == 0 ? cabe : this.bloque + (cabe - this.bloque) * .22F;
		float bloque = this.bloque, medio = x + w / 2, suelo = y + h - 30 - .52F * bloque, t = Util.getMillis() % 3_600_000 / 1000F;
		fondo(p, "ciudad", .716F, x, y, w, h, medio, y + h * .60F, suelo + .3F * bloque, bloque, luz);
		if (m != null) {
			sombra(p, medio, suelo + .22F * bloque, LADO * bloque * .96F);
			this.pieza(p, f, x + 1, y + 1, w - 2, h - 2, medio, suelo, (float) m.minY, bloque, CABECEO, this.vuelta() + 24);
		}
		if (plano) { // Lo que aún no existe, como en un plano.
			p.caja(x, y, w, h, 12, 0x482C7CD8);
			for (float ly = y + (t * 14) % 9; ly < y + h; ly += 9) {
				p.caja(x, ly, w, 1, 0, 0x2CBFE6FF);
			}
			float pasa = y + (t * .28F % 1) * h;
			p.caja(x, pasa - 16, w, 16, 0, 0x0070D0FF, 0x5070D0FF, false);
			p.caja(x, pasa, w, 1, 0, 0xA0D8F4FF);
		}
		this.celebrar(p, x, y, w, h, medio, suelo, bloque);
		String dice = mira > this.fase ? mira == this.fases ? "Así quedará al terminar" : "Así quedará en la fase " + mira : mira > 0 ? "Así estaba en la fase " + mira : this.estado.equals("FIN") ? "Obra terminada" : this.estado.equals("ANTES") ? "Empieza el " + this.marcas.get("desde") : "Así está ahora";
		float an = p.mide("gruesa_10", dice);
		p.caja(medio - an / 2 - 11, y + 9, an + 22, 20, 10, 0xB0081024);
		p.borde(medio - an / 2 - 11, y + 9, an + 22, 20, 10, 1, ARGB.color(150, luz));
		p.centrado("gruesa_10", dice, medio, y + 22.7F, an + 4, plano ? 0xFFBFE6FF : VentanaPropia.BLANCO);
		p.texto("fina_10", "Está " + this.marcas.get("donde"), x + 11, y + h - 9, 0xC0FFFFFF);
		String gira = "Arrastra para girar";
		p.texto("fina_10", gira, x + w - 11 - p.mide("fina_10", gira), y + h - 9, 0x90FFFFFF);
		enmarcar(p, x, y, w, h, luz);
		this.otra(p, this.anterior, true, x, y + h / 2);
		this.otra(p, this.siguiente, false, x + w, y + h / 2);
	}

	/** La flecha que lleva a otra de las obras. */
	private void otra(Pintor p, Boton b, boolean atras, float borde, float medio) {
		if (b == null) {
			return;
		}
		String t = this.marcas.get(atras ? "anterior" : "siguiente");
		float lado = 32, x = atras ? borde + 9 : borde - 9 - lado, an = p.mide("gruesa_10", t) * b.sobre;
		b.visible = true;
		this.ventana.colocar(b, x, medio - lado / 2, lado, lado);
		float ancho = lado + (an > 1 ? an + 10 * b.sobre : 0), ax = atras ? x : x + lado - ancho, k = b.hundido;
		p.caja(ax, medio - lado / 2 + k, ancho, lado - 2 * k, 10, ARGB.srgbLerp(b.sobre, 0xA0081024, 0xE0081024));
		p.borde(ax, medio - lado / 2 + k, ancho, lado - 2 * k, 10, 1, ARGB.srgbLerp(b.sobre, 0x50FFFFFF, 0xC0FFFFFF));
		p.icono(atras ? "anterior" : "siguiente", x + lado / 2, medio, 14, 0xFFFFFFFF);
		if (b.sobre > .4F) {
			p.recortar(ax, medio - lado / 2, ancho, lado);
			p.texto("gruesa_10", t, atras ? x + lado : ax + 10, medio + 3.6F, ARGB.color(Math.round(255 * b.sobre), 0xFFFFFF));
			p.sinRecortar();
		}
	}

	/** Las monedas que acaban de caer en la obra y, si con ellas se completa una fase, el estreno. */
	private void celebrar(Pintor p, float x, float y, float w, float h, float medio, float suelo, float bloque) {
		long ahora = Util.getMillis();
		float cae = (ahora - llueve) / (float) LLUEVE, brilla = (ahora - estrena) / (float) ESTRENA;
		if (cae < 1) {
			for (int k = 0; k < 14; k++) {
				float va = cae * 1.9F - k * .065F;
				if (va <= 0 || va >= 1) {
					continue;
				}
				float px = medio + (k * 37 % 29 / 14F - 1) * bloque * .85F, py = Mth.lerp(va * va, y - 12, suelo - bloque * (.25F + k % 3 * .22F)), lado = 15 + k % 3 * 2;
				p.imagenDe("monedas/moneda", px - lado * Math.abs(Mth.cos(va * 9 + k)) / 2, py - lado / 2, Math.max(2, Math.round(lado * Math.abs(Mth.cos(va * 9 + k)))), Math.round(lado), ARGB.color(Math.round(255 * Math.min(1, (1 - va) * 5)), 0xFFFFFF));
			}
		}
		if (brilla < 1) {
			int halo = Math.round(h * (1.2F + brilla));
			p.imagenDe("escena/brillo", medio - halo / 2F, suelo - bloque - halo / 2F, halo, halo, ARGB.color(Math.round(230 * (1 - brilla)), 0xFFF2C0));
			for (int k = 0; k < 40; k++) {
				float a = k * 2.399F, lejos = h * .62F * (1 - (1 - brilla) * (1 - brilla)) * (.45F + k * 29 % 20 / 36F), mide = 2 + k % 3;
				p.caja(medio + lejos * Mth.cos(a) - mide / 2, suelo - bloque + lejos * .8F * Mth.sin(a) + 60 * brilla * brilla - mide / 2, mide, mide, .8F, ARGB.color(Math.round(255 * (1 - brilla)), k % 3 == 0 ? 0xFFFFFF : k % 3 == 1 ? this.color : VentanaPropia.ORO));
			}
		}
	}

	private void fases(Pintor p, float x, float y, float w) {
		float an = (w - 6 * (this.fases - 1)) / this.fases;
		for (int k = 0; k < this.fases; k++) {
			Boton b = this.pasos[k];
			float bx = x + k * (an + 6), by = y, bw = an, bh = FASE, e = b.elegido < 0 ? 0 : b.elegido, s = b.sobre;
			boolean hecha = k < this.fase, ahora = k == this.fase && this.estado.equals("ABIERTA");
			b.visible = true;
			this.ventana.colocar(b, bx, by, bw, bh);
			bx -= 1.5F * e;
			by -= 1.5F * e - 1.2F * b.hundido;
			bw += 3 * e;
			bh += 3 * e;
			int suyo = hecha || ahora ? this.color : VentanaPropia.FILO;
			carta(p, bx, by, bw, bh, 9, suyo, ARGB.srgbLerp(hecha ? .26F : .08F + .14F * s, VentanaPropia.CARTA, suyo), ARGB.srgbLerp(hecha ? .16F : .04F + .10F * s, VentanaPropia.HUNDIDA, suyo), ARGB.srgbLerp(s, ARGB.srgbLerp(hecha ? .55F : .15F, VentanaPropia.LINEA, suyo), 0xFFFFFFFF), e);
			p.centrado("gruesa_13", "Fase " + (k + 1), bx + bw / 2, by + 17, bw - 8, hecha || ahora || e > .5F ? VentanaPropia.BLANCO : VentanaPropia.SUAVE);
			if (hecha) {
				hecho(p, bx + bw / 2, by + 27, 15);
			} else if (ahora) {
				barra(p, bx + 10, by + 25, bw - 20, 5, this.barra, VentanaPropia.ORO);
			} else {
				p.caja(bx + bw / 2 - 7, by + 27, 14, 2, 1, VentanaPropia.APAGADO);
			}
		}
	}

	// ---- Lo reunido ----

	private void progreso(Pintor p, float x, float y, float w) {
		VentanaPropia.hueco(p, x, y, w, PROGRESO);
		this.barra += (this.lleno - this.barra) * .10F;
		vistaBarra = this.barra;
		boolean fin = this.estado.equals("FIN"), antes = this.estado.equals("ANTES");
		String que = fin ? "Obra terminada" : antes ? "Próximamente" : "Fase " + (this.fase + 1) + " de " + this.fases;
		p.texto("gruesa_15", que, x + 13, y + 23, VentanaPropia.BLANCO);
		String cuanto = fin ? "Gracias a la ciudad" : antes ? "Empieza el " + this.marcas.get("desde") : Texto.numero(this.cuanto("lleva")) + " de ¤" + Texto.numero(this.cuanto("meta"));
		p.texto("gruesa_13", cuanto, x + w - 13 - p.mide("gruesa_13", cuanto), y + 22.5F, fin ? VentanaPropia.VERDE : VentanaPropia.ORO);
		float bx = x + 13, by = y + 33, bw = w - 26, bh = 13;
		p.caja(bx, by, bw, bh, bh / 2, 0x90060A1C);
		p.borde(bx, by, bw, bh, bh / 2, 1, 0x30FFFFFF);
		if (this.barra > .004F) {
			float va = Math.max(bh, bw * this.barra);
			p.caja(bx, by, va, bh, bh / 2, fin ? 0xFF9AF0B4 : 0xFFFFE9A0, fin ? 0xFF2F9E58 : 0xFFE79A1F, false);
			p.caja(bx + 4, by + 2, va - 8, 2, 1, 0x70FFFFFF);
			float pasa = Util.getMillis() % 2600 / 2600F * 1.5F - .25F;
			p.recortar(bx + 3, by, va - 6, bh);
			p.caja(bx + va * pasa - 14, by, 14, bh, 0, 0x00FFFFFF, 0x80FFFFFF, true);
			p.caja(bx + va * pasa, by, 14, bh, 0, 0x80FFFFFF, 0x00FFFFFF, true);
			p.sinRecortar();
		}
	}

	/** Lo que ha puesto el jugador y el premio que le toca ahora. */
	private void suyo(Pintor p, float x, float y, float w) {
		float an = Math.round(w * .36F);
		VentanaPropia.hueco(p, x, y, an, SUYO);
		int suyo = this.cuanto("suyo"), puesto = this.cuanto("puesto");
		p.desde("fina_10", "Has aportado", x + 12, y + 17, an - 20, VentanaPropia.SUAVE);
		Monedas.fijas(p, suyo, x + 12 + Monedas.todo(suyo, 19), y + 40, 19);
		p.desde("gruesa_10", puesto == 0 ? "Todavía nada" : "Vas el " + puesto + ".º", x + 12, y + 54, an - 20, puesto == 0 ? VentanaPropia.APAGADO : puesto <= 5 ? VentanaPropia.VERDE : VentanaPropia.ACOMPANA);
		float bx = x + an + 7, bw = w - an - 7;
		VentanaPropia.hueco(p, bx, y, bw, SUYO);
		Boton b = this.premios.stream().filter(q -> Integer.parseInt(q.marcas.get("precio")) > suyo).findFirst().orElse(null);
		if (b == null || this.estado.equals("FIN")) {
			p.desde("gruesa_13", b == null ? "Premios por monedas, completos" : "La obra está terminada", bx + 13, y + 27, bw - 24, VentanaPropia.BLANCO);
			p.desde("fina_12", this.estado.equals("FIN") ? "Ya no admite aportaciones." : "Ahora compites por los cinco primeros puestos.", bx + 13, y + 43, bw - 24, VentanaPropia.ACOMPANA);
			return;
		}
		int precio = Integer.parseInt(b.marcas.get("precio")), color = ARGB.opaque(Integer.parseInt(b.marcas.get("color")));
		float lado = SUYO - 14, tx = bx + lado + 15, tw = bw - lado - 25;
		p.imagenDe("escena/brillo", bx + 7 - lado * .2F, y + 7 - lado * .2F, Math.round(lado * 1.4F), Math.round(lado * 1.4F), ARGB.color(110, color));
		DibujoDePieza.pintar(p, b.marcas.get("premio"), false, bx + 7 + lado / 2, y + SUYO / 2, lado, lado, 0xFFFFFFFF);
		p.texto("fina_10", "Próximo premio", tx, y + 17, VentanaPropia.SUAVE);
		Parrafo.enLinea(p, "gruesa_13", nombre(b), tx, y + 32, tw, VentanaPropia.BLANCO, this.ventana.lleva());
		String falta = "Faltan ¤" + Texto.numero(precio - suyo);
		float mide = p.mide("gruesa_10", falta);
		barra(p, tx, y + 44, tw - mide - 9, 7, suyo / (float) precio, VentanaPropia.ORO);
		p.texto("gruesa_10", falta, tx + tw - mide, y + 51, VentanaPropia.ORO);
	}

	// ---- Los premios y quién más aporta ----

	private void premios(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		Boton senala = this.senalada(this.premios);
		long tiene = this.premios.stream().filter(b -> b.marcas.containsKey("tuyo")).count();
		if (senala == null) {
			p.texto("gruesa_10", "Premios por aportar", x + 12, y + 15, VentanaPropia.BLANCO);
			String t = tiene + " de " + this.premios.size();
			p.texto("gruesa_10", t, x + w - 12 - p.mide("gruesa_10", t), y + 15, VentanaPropia.ORO);
		} else {
			String n = nombre(senala);
			p.texto("gruesa_10", n, x + 12, y + 15, ARGB.opaque(Integer.parseInt(senala.marcas.get("color"))));
			float tx = x + 12 + p.mide("gruesa_10", n) + 5;
			Parrafo.enLinea(p, "fina_10", senala.marcas.containsKey("tuyo") ? "· ya es tuyo" : "· " + senala.marcas.get("como"), tx, y + 15, x + w - 12 - tx, VentanaPropia.ACOMPANA, this.ventana.lleva());
		}
		int n = this.premios.size();
		float an = (w - 20 - 5 * (n - 1)) / n, alto = h - 29;
		for (int k = 0; k < n; k++) {
			Boton b = this.premios.get(k);
			float bx = x + 10 + k * (an + 5), by = y + 21 + 1.2F * b.hundido, s = b.sobre;
			int color = ARGB.opaque(Integer.parseInt(b.marcas.get("color")));
			boolean tuyo = b.marcas.containsKey("tuyo");
			b.visible = true;
			this.ventana.colocar(b, bx, by, an, alto);
			carta(p, bx, by, an, alto, 8, color, ARGB.srgbLerp((tuyo ? .30F : .08F) + .16F * s, VentanaPropia.CARTA, color), ARGB.srgbLerp((tuyo ? .18F : .05F) + .14F * s, VentanaPropia.HUNDIDA, color), ARGB.srgbLerp(s, ARGB.srgbLerp(tuyo ? .6F : .25F, VentanaPropia.LINEA, color), 0xFFFFFFFF), 0);
			float lado = Math.min(an, alto) - 6 + 3 * s;
			DibujoDePieza.pintar(p, b.marcas.get("premio"), false, bx + an / 2, by + alto / 2, lado * 1.15F, lado, tuyo || s > .5F ? 0xFFFFFFFF : 0xFF9A97A8);
			if (tuyo) {
				hecho(p, bx + an - 7, by + 7, 15);
			}
		}
	}

	private void mecenas(Pintor p, float x, float y, float w) {
		VentanaPropia.hueco(p, x, y, w, MECENAS);
		p.texto("gruesa_10", "Quienes más han aportado", x + 12, y + 15, VentanaPropia.BLANCO);
		if (this.mecenas.isEmpty()) {
			p.desde("fina_12", "Nadie todavía. Puedes ser el primer nombre de su placa.", x + 12, y + 36, w - 24, VentanaPropia.ACOMPANA);
			return;
		}
		float an = (w - 24 - 12) / 3;
		for (int k = 0; k < this.mecenas.size(); k++) {
			Boton b = this.mecenas.get(k);
			float bx = x + 12 + k * (an + 6);
			p.cara(this.piel(b).body().texturePath(), true, bx, y + 22, 21, 4, 0xFF120C20);
			p.texto("gruesa_10", k + 1 + ".º", bx + 27, y + 31, k == 0 ? 0xFFFFD66E : k == 1 ? 0xFFD5DCEC : 0xFFE2A678);
			Parrafo.enLinea(p, "fina_10", b.marcas.containsKey("yo") ? "Tú" : nombre(b), bx + 27, y + 42, an - 29, b.marcas.containsKey("yo") ? VentanaPropia.VERDE : VentanaPropia.BLANCO, this.ventana.lleva());
		}
	}

	private void importe(Pintor p, int k, float x, float y, float w) {
		Boton b = this.ofrece[k];
		float h = IMPORTE, e = b.elegido < 0 ? k == cual ? 1 : 0 : b.elegido, s = b.sobre;
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		x -= 1.5F * e;
		y -= e - 1.2F * b.hundido;
		w += 3 * e;
		h += 2 * e;
		carta(p, x, y, w, h, 8, VentanaPropia.OTRO, ARGB.srgbLerp(s * .5F, VentanaPropia.CARTA, VentanaPropia.CARTA2), ARGB.srgbLerp(s * .5F, VentanaPropia.HUNDIDA, VentanaPropia.CARTA), ARGB.srgbLerp(s, VentanaPropia.LINEA, 0xFFFFFFFF), e);
		p.centrado("gruesa_15", "¤" + Texto.numero(this.importes[k]), x + w / 2, y + h / 2 + 5.5F, w - 12, this.importes[k] <= this.cuanto("monedas") ? VentanaPropia.ORO : 0xFFFF938A);
	}
}
