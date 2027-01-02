package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Los progresos de Minecraft (juego/MenuPerfil.java): a la izquierda, el que se mira, en 3D, y cómo se consigue; a la derecha, los de la página abierta, en el orden en que salen en el juego.
 * Llegan todos a la vez: al cambiar de página no hay que esperar.
 */
final class ProgresosPropios extends MenuPropio {
	private static final float PESTANA = 50, FICHA = 150, TOTAL = 44;
	/** Lo más que mide una casilla, y el hueco que queda entre dos. */
	private static final float CASILLA = 66, ENTRE = 5;
	private static final int TAREA = 0xFF5E8FE0, META = 0xFF3FB59A, RETO = 0xFFB070F0;

	/** La página abierta. Se conserva al volver a la ventana. */
	private static int pagina;
	private final List<Boton> pestanas = new ArrayList<>();
	private final Map<Boton, Figura> figuras = new HashMap<>();
	private List<List<Boton>> paginas;

	ProgresosPropios(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
	}

	private void preparar() {
		if (this.paginas != null) {
			return;
		}
		this.paginas = new ArrayList<>();
		for (Boton b : this.piezas()) {
			if (b.marcas.containsKey("pestana")) {
				this.pestanas.add(b);
				this.paginas.add(new ArrayList<>());
			} else {
				this.paginas.get(Integer.parseInt(b.marcas.get("pagina"))).add(b);
			}
		}
		this.abrir(pagina);
	}

	private void abrir(int cual) {
		pagina = cual;
		// El primero que falta; si están todos, el último.
		List<Boton> l = this.paginas.get(cual);
		this.elegida = l.stream().filter(b -> b.marcas.containsKey("falta")).findFirst().orElse(l.getLast());
	}

	@Override
	boolean alPulsar(Boton b) {
		if (b.marcas.containsKey("pestana")) {
			this.abrir(this.pestanas.indexOf(b));
		} else {
			this.elegida = b;
		}
		return true;
	}

	private static long suyos(List<Boton> l) {
		return l.stream().filter(b -> b.marcas.containsKey("suyo")).count();
	}

	private static int clase(Boton b) {
		return switch (b.marcas.get("clase")) {
			case "challenge" -> RETO;
			case "goal" -> META;
			default -> TAREA;
		};
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		List<Boton> l = this.paginas.get(pagina);
		Boton mira = this.mira(l, null);
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .36F), 276, 330);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.BRONCE);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "cumbres_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "progresos", "Progresos", this.marcas.get("resumen"), x, y, w, salida);
		this.girar();
		this.escena(p, x + M, arriba, izq, alto - FICHA - TOTAL - 20, mira);
		this.ficha(p, x + M, arriba + alto - FICHA - TOTAL - 10, izq, FICHA, mira);
		this.total(p, x + M, arriba + alto - TOTAL, izq, TOTAL);
		this.pestanas(p, dx, arriba, dw);
		this.casillas(p, dx, arriba + PESTANA + 9, dw, alto - PESTANA - 9, l);
		return new float[] {x, y, w, h};
	}

	// ---- El que se mira ----

	private void escena(Pintor p, float x, float y, float w, float h, Boton mira) {
		this.escena = new float[] {x, y, w, h};
		int luz = this.luz(clase(mira));
		float ancha = Math.min(h / 2.5F, w / 2.9F), medio = x + w / 2, cabeceo = AurasPropias.CABECEO, pies = tarima(p, x, y, w, h, ancha, luz), cabe = pies - y - 16;
		Figura f = this.figuras.computeIfAbsent(mira, b -> new Figura(this.objeto(b)));
		AABB m = f.medidas;
		if (m != null) {
			float largo = (float) Math.hypot(m.getXsize(), m.getZsize()), mide = (float) m.getYsize() * Mth.cos(cabeceo * Mth.DEG_TO_RAD) + largo * .5F * Mth.sin(cabeceo * Mth.DEG_TO_RAD);
			float bloque = Math.min(cabe / mide, TARIMA * ancha * .62F / largo);
			sombra(p, medio, pies, largo * bloque * .9F);
			this.pieza(p, f, x, y, w, h, medio, pies, (float) m.minY, bloque, cabeceo, this.vuelta());
		}
		if (mira.marcas.containsKey("suyo")) {
			conseguido(p, x + w - 12, y + 12);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** @param der dónde acaba */
	private static void conseguido(Pintor p, float der, float y) {
		float an = p.mide("gruesa_10", "Conseguido") + 28;
		p.caja(der - an, y, an, 20, 10, 0xE0103322);
		p.borde(der - an, y, an, 20, 10, 1, ARGB.color(150, VentanaPropia.VERDE));
		p.icono("hecho", der - an + 13, y + 10, 10, VentanaPropia.VERDE);
		p.texto("gruesa_10", "Conseguido", der - an + 20, y + 13.5F, VentanaPropia.VERDE);
	}

	private void ficha(Pintor p, float x, float y, float w, float h, Boton mira) {
		VentanaPropia.hueco(p, x, y, w, h);
		Map<String, String> m = mira.marcas;
		boolean suyo = m.containsKey("suyo");
		String clase = switch (m.get("clase")) {
			case "challenge" -> "Reto";
			case "goal" -> "Objetivo";
			default -> "Progreso";
		};
		p.texto("fina_12", clase, x + 14, y + 20, ARGB.srgbLerp(.45F, clase(mira), 0xFFFFFFFF));
		p.desde("gruesa_15", nombre(mira), x + 14, y + 39, w - 28, VentanaPropia.BLANCO);
		int lineas = (int) ((h - 50 - 48) / Parrafo.LINEA);
		this.explicacion.pintar(p, mira.ayuda == null ? "" : mira.ayuda, x + 13, y + 47, w - 26, lineas, false, VentanaPropia.SUAVE);
		float cy = y + h - 46;
		p.caja(x + 12, cy, w - 24, 34, 8, suyo ? 0x60103322 : 0x48060A1C);
		p.borde(x + 12, cy, w - 24, 34, 8, 1, suyo ? 0x8058C47A : 0x50FFCC4D);
		p.texto("gruesa_13", suyo ? "Recompensa cobrada" : "Recompensa", x + 24, cy + 21.5F, suyo ? VentanaPropia.VERDE : VentanaPropia.BLANCO);
		Monedas.fijas(p, Integer.parseInt(m.get("paga")), x + w - 24, cy + 26, 19);
	}

	/** Lo que se lleva de todos. */
	private void total(Pintor p, float x, float y, float w, float h) {
		int van = this.cuanto("van"), todos = this.cuanto("todos");
		int quedan = this.paginas.stream().flatMap(List::stream).filter(b -> b.marcas.containsKey("falta")).mapToInt(b -> Integer.parseInt(b.marcas.get("paga"))).sum();
		VentanaPropia.hueco(p, x, y, w, h);
		p.texto("gruesa_10", van == todos ? "Todos conseguidos" : van + " de " + todos + " conseguidos", x + 14, y + 17, van == todos ? VentanaPropia.VERDE : VentanaPropia.BLANCO);
		if (quedan > 0) {
			String t = "Por ganar: ¤" + gg.calvos.craft.juego.Texto.numero(quedan);
			p.texto("gruesa_10", t, x + w - 14 - p.mide("gruesa_10", t), y + 17, VentanaPropia.ORO);
		}
		barra(p, x + 14, y + 26, w - 28, 8, (float) van / todos, van == todos ? VentanaPropia.VERDE : VentanaPropia.ORO);
	}

	// ---- Todos ----

	private void pestanas(Pintor p, float x, float y, float w) {
		int n = this.pestanas.size();
		float an = (w - 6 * (n - 1)) / n;
		for (int k = 0; k < n; k++) {
			Boton b = this.pestanas.get(k);
			boolean esta = k == pagina;
			float cx = x + k * (an + 6), baja = esta ? 0 : 2 * b.hundido;
			b.visible = true;
			this.ventana.colocar(b, cx, y, an, PESTANA);
			VentanaPropia.tarjeta(p, cx, y, an, PESTANA, esta ? VentanaPropia.OTRO2 : VentanaPropia.CARTA, esta ? VentanaPropia.OTRO : VentanaPropia.CARTA2, VentanaPropia.FILO, esta ? 1 : b.sobre, esta ? 0 : b.hundido);
			List<Boton> l = this.paginas.get(k);
			long van = suyos(l);
			String cuenta = van + "/" + l.size();
			float mide = 24 + p.mide("gruesa_10", cuenta);
			p.objeto(this.objeto(b), cx + (an - mide) / 2 + 9, y + 16 + baja, 20);
			p.texto("gruesa_10", cuenta, cx + (an - mide) / 2 + 24, y + 20 + baja, van == l.size() ? VentanaPropia.VERDE : VentanaPropia.ACOMPANA);
			p.centrado("gruesa_10", nombre(b), cx + an / 2, y + 38 + baja, an - 8, esta ? VentanaPropia.ORO : VentanaPropia.BLANCO);
		}
	}

	private void casillas(Pintor p, float x, float y, float w, float h, List<Boton> l) {
		VentanaPropia.hueco(p, x, y, w, h);
		float cw = w - 16, ch = h - 16, lado = 0;
		int columnas = 5;
		for (int c = 5; c <= 12; c++) {
			float cabe = Math.min(CASILLA, Math.min((cw - ENTRE * (c - 1)) / c, (ch - ENTRE * (Math.ceilDiv(l.size(), c) - 1)) / Math.ceilDiv(l.size(), c)));
			if (cabe >= lado) { // Con el mismo tamaño, mejor más juntas.
				lado = cabe;
				columnas = c;
			}
		}
		// Las columnas ocupan todo el ancho.
		float paso = (cw - lado) / (columnas - 1);
		for (int i = 0; i < l.size(); i++) {
			this.progreso(p, l.get(i), x + 8 + i % columnas * paso, y + 8 + i / columnas * (lado + ENTRE), lado);
		}
	}

	private void progreso(Pintor p, Boton b, float x, float y, float lado) {
		b.visible = true;
		this.ventana.colocar(b, x, y, lado, lado);
		boolean suyo = b.marcas.containsKey("suyo"), esta = b == this.elegida;
		int c = clase(b);
		float s = b.sobre;
		if (suyo) {
			p.caja(x, y, lado, lado, 8, ARGB.srgbLerp(.18F + .2F * s, c, 0xFFFFFFFF), ARGB.srgbLerp(.42F, c, 0xFF000000), false);
			p.caja(x + 6, y + 1, lado - 12, 1, 0, 0x50FFFFFF);
		} else {
			hueco(p, x, y, lado, s, true);
		}
		p.borde(x, y, lado, lado, 8, 1, ARGB.srgbLerp(s, suyo ? ARGB.srgbLerp(.4F, c, 0xFFFFFFFF) : ARGB.color(110, c), 0xFFFFFFFF));
		ItemStack i = this.objeto(b);
		p.objeto(i, x + lado / 2, y + lado / 2 - 1.5F * s + 1.5F * b.hundido, Math.round(lado * .66F));
		if (!suyo) {
			p.caja(x + 1, y + 1, lado - 2, lado - 2, 7, ARGB.color(Math.round(76 * (1 - s)), VentanaPropia.HUNDIDA));
		} else {
			float r = lado > 50 ? 16 : 13;
			p.caja(x + lado - r - 2, y + lado - r - 2, r, r, r / 2, 0xFF1E7A43);
			p.borde(x + lado - r - 2, y + lado - r - 2, r, r, r / 2, 1, 0xFF9AF0B4);
			p.icono("hecho", x + lado - r / 2 - 2, y + lado - r / 2 - 2, Math.round(r * .55F), 0xFFFFFFFF);
		}
		if (esta) {
			p.borde(x - 1, y - 1, lado + 2, lado + 2, 9, 2, VentanaPropia.ORO);
		}
	}
}
