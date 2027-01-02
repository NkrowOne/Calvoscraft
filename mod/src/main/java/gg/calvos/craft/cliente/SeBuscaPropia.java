package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Texto;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * «Se busca» (juego/MenuSeBusca.java): a la izquierda, el cartel clavado en el tablón, con quien se elija en la foto; a la derecha, a quién se busca y los demás conectados, y debajo cuánto se ofrece.
 * Las tablas y el papel salen de herramientas/generar_tablon.py.
 */
final class SeBuscaPropia extends MenuPropio {
	private static final float OFERTA = 122, PASOS = 40, FILA = 38, TITULO = 22, ENTRE = 6;
	private static final int ROJO = 0xFFC8433A, TINTA = 0xFF42240F, SELLO = 0xFF96261F;
	/** Lo que mide el cartel, y dónde van en él la foto, el nombre y la cifra, en puntos de su dibujo. */
	private static final float ANCHO = 520, ALTO = 716, FOTO_X = 82, FOTO_Y = 168, FOTO_W = 356, FOTO_H = 317, NOMBRE = 534, CIFRA = 660;
	/** Lo que tarda el cartel en caer en su sitio, en milisegundos. */
	private static final float CLAVA = 260;
	private static final String[][] COMO = {{"Ofrece monedas", "Elige a quién y cuánto"}, {"Gana el combate", "Fuera de la ciudad"}, {"Cobra", "La recompensa es tuya"}};
	private static final String[] DETALLE = {
		"Elige a un jugador y cuánto pagas. Si nadie gana el combate en una semana, las recuperas.",
		"Solo cuenta fuera de la ciudad, y puede conseguirlo cualquier otro jugador.",
		"De cada diez monedas, nueve son para quien gana y una se queda en la ciudad."
	};

	/** Lo bajado en la lista y lo que se ofrece. Cada vez que el servidor contesta la ventana es otra. */
	private static float bajado;
	private static int cual;

	private final int[] importes, cobran;
	private final int caro;
	private final Personaje personaje = new Personaje();
	private final Parrafo[] detalles = {new Parrafo(), new Parrafo(), new Parrafo()};
	private List<Boton> todos;
	private Boton[] ofrece;
	private Boton pagar, clavado;
	private long desde;
	private float sobra, cuenta = -1;

	SeBuscaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.importes = numeros(marcas.get("importes"));
		this.cobran = numeros(marcas.get("cobran"));
		this.caro = Integer.parseInt(marcas.get("caro"));
		if (!this.sigue) {
			bajado = 0;
			cual = 0;
		}
	}

	private static int[] numeros(String t) {
		return Arrays.stream(t.split("/")).mapToInt(Integer::parseInt).toArray();
	}

	private void preparar() {
		if (this.pagar != null) {
			return;
		}
		this.todos = this.piezas();
		this.ofrece = new Boton[this.importes.length];
		for (int k = 0; k < this.importes.length; k++) {
			int n = k;
			this.ofrece[k] = this.nuevo("Ofrecer " + this.importes[k], () -> {
				cual = n;
				this.seguro = false;
			});
		}
		this.pagar = this.nuevo("Ofrecer", () -> {
			if (this.importes[cual] >= this.caro && !this.seguro && !this.elegida.marcas.get("a" + cual).startsWith("GRIS")) {
				this.seguro = true;
			} else {
				this.tocar(this.elegida.marcas.get("pieza"), cual);
			}
		});
		if (!this.todos.isEmpty()) {
			this.mira(this.todos, this.marcas.get("elegido"));
		}
	}

	/** Lo elegido son dos cosas: a quién y cuánto. */
	@Override
	boolean es(Boton b) {
		return b == this.elegida || this.pagar != null && b == this.ofrece[cual];
	}

	@Override
	boolean alPulsar(Boton b) {
		this.seguro &= b == this.elegida;
		this.elegida = b;
		return true;
	}

	@Override
	boolean rueda(float cuanto) {
		bajado = Mth.clamp(bajado - 36 * Math.signum(cuanto), 0, this.sobra);
		return this.sobra > 0;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, VitrinaPropia.ANCHO), h = Math.min(p.alto - 24, VitrinaPropia.ALTO), izq = Math.clamp(Math.round(w * .40F), 306, 360);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, null, 0, 0);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		long buscados = this.todos.stream().filter(SeBuscaPropia::buscado).count();
		this.cabecera(p, "busca", "Se busca", buscados == 0 ? "Ahora mismo no se busca a nadie." : buscados == 1 ? "Hay un jugador con recompensa." : "Hay " + buscados + " jugadores con recompensa.", x, y, w, salida);
		this.girar();
		Boton senala = this.senalada(this.todos), mira = senala == null ? this.elegida : senala;
		this.tablon(p, mira, x + M, arriba, izq, alto);
		if (this.todos.isEmpty()) {
			this.nadie(p, dx, arriba, dw, alto);
		} else {
			float pie = arriba + alto - PASOS;
			this.lista(p, dx, arriba, dw, pie - OFERTA - 16 - arriba);
			this.oferta(p, this.elegida, dx, pie - OFERTA - 8, dw);
			this.pasos(p, dx, pie, dw);
		}
		return new float[] {x, y, w, h};
	}

	private static boolean buscado(Boton b) {
		return b.marcas.get("sec").equals("0");
	}

	private static int de(Boton b, String marca) {
		return Integer.parseInt(b.marcas.get(marca));
	}

	// ---- El cartel ----

	private void tablon(Pintor p, Boton b, float x, float y, float w, float h) {
		p.caja(x - 1, y - 1, w + 2, h + 2, 13, VentanaPropia.FILO);
		p.caja(x, y, w, h, 12, 0xFF2A1A12);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		float tapa = Math.max(w / 760, h / 800);
		p.imagenDe("escena/tablon", x + w / 2 - 380 * tapa, y + h / 2 - 400 * tapa, Math.round(760 * tapa), Math.round(800 * tapa), 0xFFFFFFFF);
		if (b != this.clavado) {
			this.clavado = b;
			this.desde = Util.getMillis();
			this.cuenta = -1;
		}
		float va = Mth.clamp((Util.getMillis() - this.desde) / CLAVA, 0, 1), falta = (1 - va) * (1 - va), k = (h - 14) / ALTO, cw = ANCHO * k, ch = ALTO * k, cx = x + (w - cw) / 2, cy = y + 7 - 46 * falta;
		p.velo(cx - 10, cy + 4, cw + 24, ch + 18, ARGB.color(Math.round(190 - 90 * falta), 0xFF000000));
		p.imagenDe("escena/cartel", cx, cy, Math.round(cw), Math.round(ch), 0xFFFFFFFF);
		float medio = cx + cw / 2, fx = cx + FOTO_X * k, fy = cy + FOTO_Y * k, fw = FOTO_W * k, fh = FOTO_H * k;
		if (b == null) {
			p.girar(medio, fy + fh * .74F, 3.6F, 0);
			p.texto("gruesa_26", "?", -p.mide("gruesa_26", "?") / 2F, 0, 0xB042240F);
			p.soltar();
			p.centrado("gruesa_18", "Nadie", medio, cy + (NOMBRE + 6) * k, cw, TINTA);
			p.centrado("gruesa_18", "Sin recompensa", medio, cy + CIFRA * k, cw, 0xB096261F);
		} else {
			p.recortar(fx, fy, fw, fh);
			float mide = fh * 2.05F;
			this.personaje.pintar(this.ventana.lienzo, p, this.piel(b), medio - mide * .36F, fy + fh * .10F, mide * .72F, mide, 16, this.ventana.ratonX, this.ventana.ratonY);
			// Una foto vieja: un baño del color del papel, más oscuro por los bordes.
			p.caja(fx, fy, fw, fh, 0, 0x3A9C6A34, 0x5A6A3A1A, false);
			p.sinRecortar();
			p.borde(fx - 1, fy - 1, fw + 2, fh + 2, 0, 1, 0xC042240F);
			this.nombre(p, nombre(b), cx + 40 * k, cy + NOMBRE * k, cw - 80 * k);
			this.cifra(p, b, medio, cy + CIFRA * k, cw - 90 * k);
		}
		p.sinRecortar();
		p.borde(x, y, w, h, 12, 1, 0x50FFD9A0);
	}

	private void nombre(Pintor p, String t, float x, float base, float w) {
		for (String letra : new String[] {"gruesa_21", "gruesa_18", "gruesa_15", "gruesa_13"}) {
			if (p.mide(letra, t) <= w) {
				p.centrado(letra, t, x + w / 2, base, w, TINTA);
				return;
			}
		}
		Parrafo.enLinea(p, "gruesa_13", t, x, base, w, TINTA, this.ventana.lleva());
	}

	/** Lo que se paga por él. Al ir a ofrecer, lo que pasaría a pagarse. */
	private void cifra(Pintor p, Boton b, float medio, float base, float w) {
		boolean suma = b == this.elegida && !b.marcas.get("a" + cual).startsWith("GRIS") && (!buscado(b) || this.seguro || this.encima(this.pagar) || Arrays.stream(this.ofrece).anyMatch(this::encima));
		int senala = cual;
		for (int k = 0; k < this.ofrece.length; k++) {
			senala = b == this.elegida && this.encima(this.ofrece[k]) ? k : senala;
		}
		float toca = suma ? cobra(de(b, "pagado") + this.importes[senala]) : de(b, "cobra");
		this.cuenta = this.cuenta < 0 || Math.abs(toca - this.cuenta) < 1 ? toca : this.cuenta + (toca - this.cuenta) * .28F;
		if (this.cuenta < 1) {
			p.centrado("gruesa_18", "Sin recompensa", medio, base - 3, w, 0xB096261F);
			return;
		}
		String t = "¤" + Texto.numero(Math.round(this.cuenta));
		p.girar(medio, base, 1.22F, 0);
		p.texto("gruesa_26", t, -p.mide("gruesa_26", t) / 2F, 0, SELLO);
		p.soltar();
		if (suma) {
			p.centrado("gruesa_10", "con tu oferta", medio, base + 14, w, ARGB.color(Math.round(170 + 60 * Mth.sin(Util.getMillis() / 260F)), TINTA));
		}
	}

	/** Lo que se cobra de esas monedas, como en juego/SeBusca.java. */
	private int cobra(int pagadas) {
		return Math.round(pagadas * (this.cobran[0] / (float) this.importes[0]));
	}

	// ---- La lista ----

	/** Cuando no hay nadie a quien buscar ni por quien ofrecer nada: cómo funciona, en grande. */
	private void nadie(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		p.centrado("gruesa_18", "El tablón está vacío", x + w / 2, y + 34, w - 24, VentanaPropia.BLANCO);
		p.centrado("fina_12", "Cuando haya otros jugadores conectados, podrás ofrecer una recompensa.", x + w / 2, y + 52, w - 24, VentanaPropia.ACOMPANA);
		float alto = (h - 68 - 12 - 2 * 8) / 3;
		for (int k = 0; k < 3; k++) {
			float cy = y + 68 + k * (alto + 8), medio = cy + alto / 2;
			p.caja(x + 12, cy, w - 24, alto, 10, VentanaPropia.CARTA, VentanaPropia.HUNDIDA, false);
			p.borde(x + 12, cy, w - 24, alto, 10, 1, VentanaPropia.LINEA);
			p.caja(x + 26, medio - 18, 36, 36, 18, 0xFFFFE08A, VentanaPropia.ORO, false);
			p.centrado("gruesa_18", String.valueOf(k + 1), x + 44, medio + 6.5F, 36, VentanaPropia.TINTA);
			int lineas = Math.min(2, Parrafo.lineas(p, DETALLE[k], w - 24 - 80));
			float ty = medio - (18 + lineas * Parrafo.LINEA) / 2;
			p.desde("gruesa_15", COMO[k][0], x + 78, ty + 13, w - 24 - 80, VentanaPropia.BLANCO);
			this.detalles[k].pintar(p, DETALLE[k], x + 78, ty + 19, w - 24 - 80, 2, false, VentanaPropia.ACOMPANA);
		}
	}

	private void lista(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		float ax = x + 8, libre = w - 16, fw = (libre - ENTRE) / 2, todo = 4;
		List<List<Boton>> grupos = List.of(this.todos.stream().filter(SeBuscaPropia::buscado).toList(), this.todos.stream().filter(b -> !buscado(b)).toList());
		for (List<Boton> l : grupos) {
			todo += l.isEmpty() ? 0 : TITULO + Math.ceilDiv(l.size(), 2) * (FILA + ENTRE) + 2;
		}
		this.sobra = Math.max(0, todo - h + 2);
		bajado = Mth.clamp(bajado, 0, this.sobra);
		if (this.sobra > 0) {
			libre -= 7;
			fw = (libre - ENTRE) / 2;
		}
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		float ly = y + 2 - bajado;
		for (int n = 0; n < 2; n++) {
			List<Boton> l = grupos.get(n);
			if (l.isEmpty()) {
				continue;
			}
			String que = n == 0 ? "Con recompensa" : "Otros jugadores conectados", cuantos = String.valueOf(l.size());
			if (ly + TITULO > y && ly < y + h) {
				p.caja(ax, ly + 6, 3, 11, 1.5F, n == 0 ? VentanaPropia.ORO : VentanaPropia.FILO);
				p.texto("gruesa_10", que, ax + 9, ly + 15, VentanaPropia.BLANCO);
				float a = ax + 9 + p.mide("gruesa_10", que) + 9, z = ax + libre - p.mide("gruesa_10", cuantos);
				p.caja(a, ly + 11, z - a - 8, 1, 0, 0x50FFFFFF, 0x00FFFFFF, true);
				p.texto("gruesa_10", cuantos, z, ly + 15, VentanaPropia.ACOMPANA);
			}
			ly += TITULO;
			for (int pasada = 0; pasada < 2; pasada++) { // La elegida sale por delante de las demás.
				for (int k = 0; k < l.size(); k++) {
					Boton b = l.get(k);
					float by = ly + k / 2 * (FILA + ENTRE);
					if (b == this.elegida == (pasada == 1) && by + FILA > y && by < y + h) {
						this.ficha(p, b, ax + k % 2 * (fw + ENTRE), by, fw, y, y + h);
					}
				}
			}
			ly += Math.ceilDiv(l.size(), 2) * (FILA + ENTRE) + 2;
		}
		p.sinRecortar();
		if (this.sobra > 0) {
			float mide = Math.max(24, (h - 12) * h / (h + this.sobra));
			p.caja(x + w - 7, y + 6, 3, h - 12, 1.5F, 0x40060A1C);
			p.caja(x + w - 7, y + 6 + (h - 12 - mide) * bajado / this.sobra, 3, mide, 1.5F, VentanaPropia.FILO);
		}
	}

	private void ficha(Pintor p, Boton b, float x, float y, float w, float techo, float suelo) {
		float a = Math.max(y, techo), z = Math.min(y + FILA, suelo), e = this.destaca(b), s = b.sobre, h = FILA;
		if (z - a > 6) {
			b.visible = true;
			this.ventana.colocar(b, x, a, w, z - a);
		}
		x -= 2 * e;
		y -= 1.5F * e - 1.2F * b.hundido;
		w += 4 * e;
		h += 3 * e;
		carta(p, x, y, w, h, 9, ROJO, ARGB.srgbLerp(s * .5F, VentanaPropia.CARTA, VentanaPropia.CARTA2), ARGB.srgbLerp(s * .5F, VentanaPropia.HUNDIDA, VentanaPropia.CARTA), ARGB.srgbLerp(s, VentanaPropia.LINEA, 0xFFFFFFFF), e);
		p.caja(x + 5, y + 5, h - 10, h - 10, 6, 0xFF1A0E0C);
		p.cara(this.piel(b).body().texturePath(), true, x + 6, y + 6, Math.round(h - 12), 5, 0xFF1A0E0C);
		float tx = x + h + 3, an = x + w - 8 - tx;
		int paga = de(b, "cobra");
		Parrafo.enLinea(p, "gruesa_13", nombre(b), tx, y + 17, an, VentanaPropia.BLANCO, this.ventana.lleva());
		if (b.marcas.containsKey("yo")) {
			p.desde("gruesa_10", "¤" + Texto.numero(paga) + " · Eres tú", tx, y + 31, an, 0xFFFFB4A8);
		} else {
			p.desde(paga > 0 ? "gruesa_10" : "fina_10", paga > 0 ? "¤" + Texto.numero(paga) : "Sin recompensa", tx, y + 31, an, paga > 0 ? VentanaPropia.ORO : VentanaPropia.SUAVE);
		}
	}

	// ---- Cuánto se ofrece ----

	private void oferta(Pintor p, Boton b, float x, float y, float w) {
		VentanaPropia.hueco(p, x, y, w, OFERTA);
		Map<String, String> m = b.marcas;
		String no = m.get("no" + cual), dice;
		if (no != null) {
			dice = no;
		} else if (buscado(b)) {
			int dias = de(b, "dias");
dice = m.get("pagan") + (dias <= 1 ? " Termina hoy." : " Quedan " + dias + " días para cobrarla.");
		} else {
			dice = "Si nadie la cobra en una semana, recuperas tus monedas.";
		}
		p.desde("gruesa_13", buscado(b) ? "¿Cuánto añades por " + nombre(b) + "?" : "¿Cuánto ofreces por " + nombre(b) + "?", x + 12, y + 20, w - 24, VentanaPropia.BLANCO);
		Parrafo.enLinea(p, "fina_12", dice, x + 12, y + 36, w - 24, no != null ? 0xFFFFB4A8 : VentanaPropia.ACOMPANA, this.ventana.lleva());
		float an = (w - 24 - 2 * 7) / this.importes.length;
		for (int k = 0; k < this.importes.length; k++) {
			this.importe(p, k, x + 12 + k * (an + 7), y + 43, an, 32);
		}
		if (this.seguro) {
			this.macizo(p, this.pagar, Color.VERDE, gg.calvos.craft.Precio.boton(CONFIRMA, "¤" + Texto.numero(this.importes[cual])), x + 12, y + OFERTA - 42, w - 24, 34);
		} else {
			this.accion(p, this.pagar, m.get("a" + cual), x + 12, y + OFERTA - 42, w - 24, 34);
		}
	}

	private void importe(Pintor p, int k, float x, float y, float w, float h) {
		Boton b = this.ofrece[k];
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		float e = b.elegido < 0 ? k == cual ? 1 : 0 : b.elegido, s = b.sobre;
		boolean alcanza = this.importes[k] <= this.cuanto("monedas");
		x -= 1.5F * e;
		y -= e - 1.2F * b.hundido;
		w += 3 * e;
		h += 2 * e;
		carta(p, x, y, w, h, 8, ROJO, ARGB.srgbLerp(s * .5F, VentanaPropia.CARTA, VentanaPropia.CARTA2), ARGB.srgbLerp(s * .5F, VentanaPropia.HUNDIDA, VentanaPropia.CARTA), ARGB.srgbLerp(s, VentanaPropia.LINEA, 0xFFFFFFFF), e);
		String t = "¤" + Texto.numero(this.importes[k]), cobra = "cobra ¤" + Texto.numero(this.cobran[k]);
		p.texto("gruesa_15", t, x + 10, y + h / 2 + 5.5F, alcanza ? VentanaPropia.ORO : 0xFFFF938A);
		p.texto("fina_10", cobra, x + w - 9 - p.mide("fina_10", cobra), y + h / 2 + 4, ARGB.srgbLerp(e, VentanaPropia.SUAVE, 0xFFFFFFFF));
	}

	// ---- Cómo funciona ----

	private void pasos(Pintor p, float x, float y, float w) {
		float an = (w - 12) / 3;
		for (int k = 0; k < 3; k++) {
			float cx = x + k * (an + 6);
			VentanaPropia.hueco(p, cx, y, an, PASOS);
			p.caja(cx + 8, y + PASOS / 2 - 9, 18, 18, 9, 0xFFFFE08A, VentanaPropia.ORO, false);
			p.centrado("gruesa_10", String.valueOf(k + 1), cx + 17, y + PASOS / 2 + 3.7F, 18, VentanaPropia.TINTA);
			p.desde("gruesa_10", COMO[k][0], cx + 32, y + 17, an - 38, VentanaPropia.BLANCO);
			p.desde("fina_10", COMO[k][1], cx + 32, y + 30, an - 38, VentanaPropia.SUAVE);
		}
	}
}
