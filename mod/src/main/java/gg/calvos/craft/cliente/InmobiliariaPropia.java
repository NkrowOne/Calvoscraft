package gg.calvos.craft.cliente;

import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Texto;
import gg.calvos.craft.juego.Vecindad;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * La Inmobiliaria (juego/MenuInmobiliaria.java): la ciudad vista desde el aire, con las parcelas que se pueden conseguir señaladas en su sitio, y a la derecha la lista.
 * Al elegir una, se vuela hasta ella. El plano se puede arrastrar y, con la rueda, acercar.
 */
final class InmobiliariaPropia extends TiendaPropia {
	/** Los barrios, en el orden de los botones, y el color con el que salen en los carteles de la ciudad (herramientas/plano_ciudad.py). */
	private static final List<String> BARRIOS = List.of("norte", "sur", "este", "oeste", "artes");
	private static final int[] COLORES = {0xFF7C46C0, 0xFFE07F2C, 0xFF42B068, 0xFF3E94E8, 0xFFC23A54};
	private static final float FILA = 46, AIRE = 6, FILTROS = 24, TITULO = 22, FICHA = 124, DENTRO = 10;
	/** El barrio que se ha elegido, o -1. */
	private static int barrio = -1;
	private static float bajado;

	private final List<Boton> todas = new ArrayList<>(), filtros = new ArrayList<>();
	private final Map<Boton, Boton> pines = new IdentityHashMap<>();
	private final Parrafo texto = new Parrafo();
	private final List<String> mias;
	private Boton visitar, hacer, cambiar;
	private float sobra;
	private final PlanoAereo plano;
	private boolean abierta;

	InmobiliariaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.mias = List.of(marcas.getOrDefault("mias", "").split("/"));
		this.plano = new PlanoAereo(ventana);
		if (this.plano.nuevo) {
			barrio = -1;
			bajado = 0;
		}
	}

	// ---- Las parcelas ----

	private static Plano.Parcela parcela(Boton b) {
		return Plano.PARCELAS.get(Integer.parseInt(b.marcas.get("pieza").substring(1)) - 1);
	}

	/** El de cada una, por su número. */
	private int barrio(Boton b) {
		return Character.digit(this.marcas.get("barrios").charAt(parcela(b).id() - 1), 10);
	}

	private static String nombreBarrio(int cual) {
		String n = BARRIOS.get(cual);
		return "Barrio " + (n.equals("artes") ? "de las Artes" : Character.toUpperCase(n.charAt(0)) + n.substring(1));
	}

	private static boolean libre(Boton b) {
		return b.marcas.containsKey("libre");
	}

	@Override
	void preparar() {
		if (this.visitar != null) {
			return;
		}
		super.preparar();
		this.todas.addAll(this.piezas());
		// De las libres solo llega el número: lo demás ya se sabe aquí.
		List<Boton> libres = new ArrayList<>();
		for (String t : this.marcas.getOrDefault("libres", "").split("/")) {
			if (!t.isEmpty()) {
				String[] q = t.split("\\.");
				Boton[] b = new Boton[1];
				b[0] = this.nuevo("Parcela " + q[0], () -> this.elegir(b[0]));
				b[0].marcas.putAll(Map.of("pieza", "p" + q[0], "libre", "", "zona", q[1], "cuesta", this.marcas.get("precio")));
				libres.add(b[0]);
			}
		}
		libres.sort(Comparator.comparingInt(b -> Vecindad.plaza(parcela(b))));
		this.todas.addAll(libres);
		for (Boton b : this.todas) {
			this.pines.put(b, this.nuevo("Ver en el plano", () -> this.elegir(b)));
		}
		for (int k = -1; k < BARRIOS.size(); k++) {
			int cual = k;
			this.filtros.add(this.nuevo("Barrio", () -> {
				barrio = cual;
				bajado = 0;
				if (this.elegida != null && !this.seVe(this.elegida)) {
					this.visibles().stream().findFirst().ifPresent(this::elegir);
				}
			}));
		}
		this.visitar = this.nuevo("Visitar", () -> this.tocar("visita", parcela(this.elegida).id()));
		this.cambiar = this.nuevo("Cambiar", () -> this.tocar(this.elegida.marcas.get("pieza"), 1));
		this.hacer = this.nuevo("Hacer", () -> {
			if (libre(this.elegida)) {
				this.tocar("libre", parcela(this.elegida).id());
			} else {
				this.tocar(this.elegida.marcas.get("pieza"), 0);
			}
		});
	}

	private boolean seVe(Boton b) {
		return barrio < 0 || this.hay("recibes") || barrio(b) == barrio;
	}

	private List<Boton> visibles() {
		return this.todas.stream().filter(this::seVe).toList();
	}

	@Override
	boolean alPulsar(Boton b) {
		this.elegir(b);
		return true;
	}

	private void elegir(Boton b) {
		boolean espera = this.elegida != null && b != this.elegida && this.orden(this.elegida).startsWith("VERDE ");
		this.elegida = b;
		this.volar();
		if (espera) {
			this.tocar("elige", 0); // La otra esperaba el segundo clic: ya no.
		}
	}

	/** De qué color es su botón y qué dice. */
	private String orden(Boton b) {
		return !libre(b) ? b.marcas.get("a0") : b.marcas.get("pieza").equals(this.marcas.get("seguro")) ? this.marcas.get("a0seguro") : this.marcas.get("a0");
	}

	// ---- El plano ----

	private void volar() {
		Plano.Parcela q = parcela(this.elegida);
		this.plano.volar(this.plano.encima(q.minX() + q.lado() / 2F, q.y() + 1, q.minZ() + q.lado() / 2F, q.lado() > 40 ? 2 : q.lado() > 20 ? 3 : 4), this.elegida.marcas.get("pieza"), 0);
	}

	@Override
	boolean coger(float x, float y) {
		return this.plano.coger(x, y);
	}

	@Override
	boolean arrastrar(float dx, float dy) {
		return this.plano.arrastrar(dx, dy);
	}

	@Override
	void soltar() {
		this.plano.soltar();
	}

	@Override
	boolean rueda(float cuanto) {
		if (this.plano.rueda(cuanto)) {
			return true;
		}
		bajado = Mth.clamp(bajado - 34 * cuanto, 0, this.sobra);
		return this.sobra > .5F;
	}

	// ---- El dibujo ----

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), lista = Math.clamp(Math.round(w * .37F), 290, 330);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CABECERA + M, alto = h - CABECERA - 2 * M, mw = w - lista - 3 * M, lx = x + w - M - lista;
		VentanaPropia.tintar(tinte(this.marcas.get("figura")));
		VentanaPropia.marco(p, x, y, w, h);
		this.toldo(p, x, y, w, salida);
		if (this.elegida == null) {
			String pedida = this.marcas.get("elegido");
			this.elegida = this.todas.stream().filter(b -> b.marcas.get("pieza").equals(pedida)).findFirst().or(() -> this.visibles().stream().findFirst()).orElse(null);
		}
		this.plano.poner(p, x + M, arriba, mw, alto, this.elegida == null ? 0 : FICHA + DENTRO);
		this.ciudad(p, x + M, arriba, mw, alto);
		if (this.elegida != null) {
			this.ficha(p, x + M + DENTRO, arriba + alto - DENTRO - FICHA, mw - 2 * DENTRO, FICHA, this.elegida);
		}
		this.plano.rematar(p);
		this.pestanas(p, lx, arriba, lista);
		float baja = PESTANA + 9;
		if (!this.hay("recibes")) {
			this.filtros(p, lx, arriba + baja, lista);
			baja += FILTROS + 8;
		}
		this.lista(p, lx, arriba + baja, lista, alto - baja);
		return new float[] {x, y, w, h};
	}

	private void ciudad(Pintor p, float x, float y, float w, float h) {
		if (!this.plano.pintar(p)) {
			return;
		}
		if (this.elegida != null && (this.plano.lejosDe(this.elegida.marcas.get("pieza")))) { // Al abrir y en otra pestaña: la primera de las suyas.
			this.volar();
		}
		if (this.elegida != null) {
			this.terreno(p, x, y, w, h);
		}
		this.plano.yo(p);
		for (String m : this.mias) { // Las suyas, para saber cuáles quedan cerca.
			if (!m.isEmpty() && !this.hay("recibes")) {
				Plano.Parcela q = Plano.PARCELAS.get(Integer.parseInt(m) - 1);
				this.letrero(p, "Tuya", this.medioX(q), this.medioY(q), 0xFF1E7A43, 0);
			}
		}
		Boton senala = this.visibles().stream().filter(b -> b.sobre > .3F || this.pines.get(b).sobre > .3F).findFirst().orElse(null);
		for (Boton b : this.visibles()) {
			if (b != this.elegida && b != senala) {
				this.pin(p, b, 0);
			}
		}
		if (senala != null && senala != this.elegida) {
			this.pin(p, senala, Math.max(senala.sobre, this.pines.get(senala).sobre));
		}
		if (this.elegida != null) {
			this.senal(p);
		}
		this.plano.acabar(p);
		for (Boton b : this.visibles()) {
			Plano.Parcela q = parcela(b);
			boolean esta = b == this.elegida;
			int color = COLORES[barrio(b)];
			this.plano.punto(p, q.minX() + q.lado() / 2F, q.y() + 1, q.minZ() + q.lado() / 2F, esta ? 3.5F : 1.8F + 1.5F * b.sobre, esta ? color : ARGB.srgbLerp(.35F, color, 0xFFFFFFFF), esta);
		}
		this.plano.enmarcar(p);
	}

	private float medioX(Plano.Parcela q) {
		return this.plano.x(q.minX() + q.lado() / 2F);
	}

	private float medioY(Plano.Parcela q) {
		return this.plano.y(q.y() + 1, q.minZ() + q.lado() / 2F);
	}

	/** El terreno de la elegida, a plena luz; el resto de la ciudad, algo más oscuro. */
	private void terreno(Pintor p, float x, float y, float w, float h) {
		Plano.Parcela q = parcela(this.elegida);
		float x0 = this.plano.x(q.minX()), x1 = this.plano.x(q.maxX() + 1), y0 = this.plano.y(q.y() + 1, q.minZ()), y1 = this.plano.y(q.y() + 1, q.maxZ() + 1);
		float llega = this.plano.llega(), late = .5F + .5F * Mth.sin(Util.getMillis() % 3_600_000 / 520F);
		int noche = ARGB.color(Math.round(72 * llega), 0xFF050A1C);
		float a = Mth.clamp(y0, y, y + h), b = Mth.clamp(y1, y, y + h), c = Mth.clamp(x0, x, x + w), d = Mth.clamp(x1, x, x + w);
		p.caja(x, y, w, a - y, 0, noche);
		p.caja(x, b, w, y + h - b, 0, noche);
		p.caja(x, a, c - x, b - a, 0, noche);
		p.caja(d, a, x + w - d, b - a, 0, noche);
		int color = COLORES[barrio(this.elegida)];
		p.caja(x0, y0, x1 - x0, y1 - y0, 0, ARGB.color(Math.round((26 + 30 * late) * llega), 0xFFFFFFFF));
		p.borde(x0 - 1.5F, y0 - 1.5F, x1 - x0 + 3, y1 - y0 + 3, 4, 3.5F, ARGB.color(Math.round(120 * llega), color));
		p.borde(x0, y0, x1 - x0, y1 - y0, 3, 1.5F, ARGB.color(Math.round(235 * llega), 0xFFFFFFFF));
	}

	/** Una de la lista, en su sitio: su número o, si la vende otro jugador, lo que pide. */
	private void pin(Pintor p, Boton b, float e) {
		Plano.Parcela q = parcela(b);
		float cx = this.medioX(q), cy = this.medioY(q);
		if (!this.plano.cabe(cx, cy, -20)) {
			return;
		}
		boolean vende = b.marcas.containsKey("vende");
		String t = vende ? "¤" + Texto.numero(Integer.parseInt(b.marcas.get("cuesta"))) : String.valueOf(q.id());
		float an = this.letrero(p, t, cx, cy, vende ? 0xFF2B1D10 : COLORES[barrio(b)], e);
		Boton pin = this.pines.get(b);
		if (this.plano.cabe(cx, cy, an / 2)) {
			pin.visible = true;
			this.ventana.colocar(pin, cx - an / 2, cy - 9, an, 18);
		}
	}

	/** @return lo que mide de ancho */
	private float letrero(Pintor p, String t, float cx, float cy, int color, float e) {
		float an = Math.max(22, p.mide("gruesa_10", t) + 12) + 6 * e, al = 17 + 4 * e;
		p.caja(cx - an / 2, cy - al / 2 + 1.5F, an, al, al / 2, 0x80000000);
		p.caja(cx - an / 2, cy - al / 2, an, al, al / 2, ARGB.srgbLerp(.22F + .2F * e, color, 0xFFFFFFFF), color, false);
		p.borde(cx - an / 2, cy - al / 2, an, al, al / 2, 1, ARGB.srgbLerp(.35F + .6F * e, color, 0xFFFFFFFF));
		p.centrado("gruesa_10", t, cx, cy + 3.5F, an, t.startsWith("¤") ? VentanaPropia.ORO : 0xFFFFFFFF);
		return an;
	}

	/** El cartel con el número, clavado en la elegida. */
	private void senal(Pintor p) {
		Plano.Parcela q = parcela(this.elegida);
		int color = COLORES[barrio(this.elegida)];
		float cx = this.medioX(q), pie = this.medioY(q), bota = 2.5F * Mth.sin(Util.getMillis() % 3_600_000 / 420F);
		String t = "Nº " + q.id();
		float an = p.mide("gruesa_15", t) + 24, al = 27, y = pie - 44 + bota;
		p.imagenDe("escena/brillo", cx - 16, pie - 5, 32, 11, 0xB0000000);
		p.caja(cx - 1.5F, y + al - 2, 3, pie - y - al + 2, 1, 0xFFFFFFFF, 0xFFC9D2E6, false);
		p.caja(cx - an / 2, y + 2, an, al, 9, 0x80000000);
		p.caja(cx - an / 2, y, an, al, 9, ARGB.srgbLerp(.24F, color, 0xFFFFFFFF), color, false);
		p.borde(cx - an / 2, y, an, al, 9, 1.5F, 0xFFFFFFFF);
		p.centrado("gruesa_15", t, cx, y + 18.5F, an - 8, 0xFFFFFFFF);
	}

	// ---- La elegida ----

	private void ficha(Pintor p, float x, float y, float w, float h, Boton b) {
		Plano.Parcela q = parcela(b);
		int cual = barrio(b), color = COLORES[cual];
		p.velo(x - 12, y - 8, w + 24, h + 24, 0xC0000000);
		p.caja(x, y, w, h, 11, ARGB.color(246, ARGB.srgbLerp(.25F, VentanaPropia.HUNDIDA, VentanaPropia.PANEL)), ARGB.color(250, VentanaPropia.HUNDIDA), false);
		p.borde(x, y, w, h, 11, 1, 0x38FFFFFF);
		float tx = x + 16, der = x + w - 14;
		String n = nombreBarrio(cual);
		float an = p.mide("gruesa_10", n) + 20;
		p.caja(der - an, y + 12, an, 19, 9.5F, ARGB.srgbLerp(.2F, color, 0xFFFFFFFF), color, false);
		p.texto("gruesa_10", n, der - an + 10, y + 25, 0xFFFFFFFF);
		p.desde("gruesa_18", "Parcela " + q.id(), tx, y + 28, der - an - tx - 10, VentanaPropia.BLANCO);
		String t = q.tamano().nombre;
		p.desde("fina_12", Character.toUpperCase(t.charAt(0)) + t.substring(1) + ", de " + q.lado() + "×" + q.lado() + " bloques, a " + Vecindad.plaza(q) + " m de la plaza", tx, y + 46, w - 30, VentanaPropia.ACOMPANA);
		String que = libre(b) ? Vecindad.frase(Integer.parseInt(b.marcas.get("zona"))) + ". " + this.marcas.get("que") : b.marcas.containsKey("vende") ? "La vende " + b.marcas.get("vende") + ". " + Objects.requireNonNullElse(b.ayuda, "") : Objects.requireNonNullElse(b.ayuda, "");
		this.texto.pintar(p, que, tx, y + 51, w - 30, 2, false, VentanaPropia.BLANCO);
		float by = y + h - 42, bw = 92;
		this.accion(p, this.visitar, "OTRO Visitar", x + 12, by, bw, 32);
		float mx = x + 12 + bw + 7;
		if (b.marcas.containsKey("a1")) {
			float cw = 128;
			this.accion(p, this.cambiar, b.marcas.get("a1"), mx, by, cw, 32);
			mx += cw + 7;
		}
		this.accion(p, this.hacer, this.orden(b), mx, by, x + w - 12 - mx, 32);
	}

	// ---- La lista ----

	private void filtros(Pintor p, float x, float y, float w) {
		float entre = 5, an = (w - entre * (this.filtros.size() - 1)) / this.filtros.size();
		for (int k = 0; k < this.filtros.size(); k++) {
			Boton b = this.filtros.get(k);
			int cual = k - 1;
			boolean esta = cual == barrio, hay = cual < 0 || this.todas.stream().anyMatch(q -> barrio(q) == cual);
			int color = cual < 0 ? VentanaPropia.OTRO : COLORES[cual];
			float cx = x + k * (an + entre), s = hay ? b.sobre : 0;
			String t = cual < 0 ? "Todos" : Character.toUpperCase(BARRIOS.get(cual).charAt(0)) + BARRIOS.get(cual).substring(1);
			if (hay) {
				b.visible = true;
				this.ventana.colocar(b, cx, y, an, FILTROS);
			}
			p.caja(cx, y + 1.5F, an, FILTROS, 8, 0x60000000);
			p.caja(cx, y, an, FILTROS, 8, esta ? ARGB.srgbLerp(.2F, color, 0xFFFFFFFF) : ARGB.srgbLerp(.14F + .2F * s, VentanaPropia.CARTA, color), esta ? color : ARGB.srgbLerp(.1F + .16F * s, VentanaPropia.CARTA2, color), false);
			p.borde(cx, y, an, FILTROS, 8, 1, esta ? ARGB.srgbLerp(.5F, color, 0xFFFFFFFF) : ARGB.color(hay ? 110 + Math.round(120 * s) : 40, ARGB.srgbLerp(.3F, color, 0xFFFFFFFF)));
			p.centrado("gruesa_10", t, cx + an / 2, y + 15.5F, an - 4, esta ? 0xFFFFFFFF : hay ? ARGB.srgbLerp(.55F + .45F * s, color, 0xFFFFFFFF) : 0xFF5C6784);
		}
	}

	/** Un título o una parcela. */
	private record Renglon(String titulo, String lado, Boton parcela) {
	}

	private void lista(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		List<Boton> l = this.visibles();
		if (l.isEmpty()) {
			p.centrado("gruesa_15", this.todas.isEmpty() ? this.marcas.get("vacio") : "Aquí no hay ninguna", x + w / 2, y + h / 2 - 8, w - 24, VentanaPropia.BLANCO);
			p.centrado("fina_12", this.todas.isEmpty() ? this.marcas.get("vacio2") : "Elige otro barrio de la ciudad.", x + w / 2, y + h / 2 + 12, w - 20, VentanaPropia.SUAVE);
			return;
		}
		List<Renglon> q = new ArrayList<>();
		if (this.hay("recibes")) {
			q.add(new Renglon("Tus parcelas", "De cada venta recibes el " + this.marcas.get("recibes") + " %", null));
			l.forEach(b -> q.add(new Renglon(null, null, b)));
		} else {
			List<Boton> venden = l.stream().filter(b -> !libre(b)).toList(), libres = l.stream().filter(InmobiliariaPropia::libre).toList();
			if (!venden.isEmpty()) {
				q.add(new Renglon("De otros jugadores", String.valueOf(venden.size()), null));
				venden.forEach(b -> q.add(new Renglon(null, null, b)));
			}
			if (!libres.isEmpty()) {
				q.add(new Renglon("Libres", libres.size() == 1 ? "Queda 1" : "Quedan " + libres.size(), null));
				libres.forEach(b -> q.add(new Renglon(null, null, b)));
			}
		}
		float largo = 8, dentro = h - 2;
		for (Renglon r : q) {
			if (r.parcela == this.elegida && !this.abierta) { // Al abrir, que se vea la elegida.
				this.abierta = true;
				if (largo < bajado || largo + FILA > bajado + dentro) {
					bajado = largo - (dentro - FILA) / 2;
				}
			}
			largo += r.parcela == null ? TITULO : FILA + AIRE;
		}
		this.sobra = Math.max(0, largo + 2 - dentro);
		bajado = Mth.clamp(bajado, 0, this.sobra);
		boolean corre = this.sobra > .5F;
		float fw = w - 16 - (corre ? 7 : 0), cy = y + 8 - bajado;
		p.recortar(x + 1, y + 1, w - 2, dentro);
		Runnable ultima = () -> {
		};
		for (Renglon r : q) {
			float ry = cy;
			if (r.parcela == null) {
				float an = p.mide("fina_12", r.lado);
				VentanaPropia.seccion(p, r.titulo, x + 9, ry + 13, fw - an - 8);
				p.texto("fina_12", r.lado, x + 8 + fw - an, ry + 13, VentanaPropia.SUAVE);
				cy += TITULO;
				continue;
			}
			cy += FILA + AIRE;
			if (ry + FILA < y - 20 || ry > y + h + 20) {
				continue;
			}
			if (r.parcela == this.elegida) {
				ultima = () -> this.fila(p, r.parcela, x + 8, ry, fw, y, y + h);
			} else {
				this.fila(p, r.parcela, x + 8, ry, fw, y, y + h);
			}
		}
		ultima.run();
		p.sinRecortar();
		if (corre) {
			float mide = Math.max(28, dentro * dentro / (dentro + this.sobra));
			p.caja(x + w - 8, y + 6, 3, h - 12, 1.5F, 0x40060A1C);
			p.caja(x + w - 8, y + 6 + (h - 12 - mide) * bajado / this.sobra, 3, mide, 1.5F, VentanaPropia.FILO);
		}
	}

	private void fila(Pintor p, Boton b, float x, float y, float w, float techo, float suelo) {
		float a = Math.max(y, techo), z = Math.min(y + FILA, suelo), e = this.destaca(b), s = Math.max(b.sobre, this.pines.get(b).sobre), h = FILA;
		if (z - a > 4) {
			b.visible = true;
			this.ventana.colocar(b, x, a, w, z - a);
		}
		Plano.Parcela q = parcela(b);
		int cual = barrio(b), color = COLORES[cual];
		x -= 2 * e;
		y -= 1.5F * e - 1.5F * b.hundido;
		w += 4 * e;
		h += 3 * e;
		carta(p, x, y, w, h, 9, color, ARGB.srgbLerp(.10F + .14F * s, VentanaPropia.CARTA, color), ARGB.srgbLerp(.04F + .1F * s, VentanaPropia.HUNDIDA, color), ARGB.srgbLerp(s, ARGB.srgbLerp(.2F, VentanaPropia.FILO, color), 0xFFFFFFFF), e);
		float lado = 32, cy = y + h / 2;
		p.caja(x + 7, cy - lado / 2 + 1.5F, lado, lado, 7, 0x60000000);
		p.caja(x + 7, cy - lado / 2, lado, lado, 7, ARGB.srgbLerp(.24F, color, 0xFFFFFFFF), color, false);
		p.borde(x + 7, cy - lado / 2, lado, lado, 7, 1, ARGB.srgbLerp(.5F, color, 0xFFFFFFFF));
		p.centrado("gruesa_13", String.valueOf(q.id()), x + 7 + lado / 2, cy + 4.5F, lado - 3, 0xFFFFFFFF);
		float tx = x + lado + 17, der = x + w - 11;
		int precio = Integer.parseInt(b.marcas.getOrDefault("cuesta", "0"));
		boolean mia = b.marcas.containsKey("mia");
		if (!mia || precio > 0) {
			String t = precio == 0 ? "Gratis" : "¤" + Texto.numero(precio);
			float an = p.mide("gruesa_13", t);
			p.texto("gruesa_13", t, der - an, cy + 4.5F, precio == 0 ? VentanaPropia.VERDE : precio > this.cuanto("monedas") && !mia ? 0xFFFF938A : VentanaPropia.ORO);
			der -= an + 10;
		}
		p.desde("gruesa_13", nombreBarrio(cual), tx, cy - 3, der - tx, VentanaPropia.BLANCO);
		String de = mia ? precio > 0 ? "En venta" : Character.toUpperCase(q.tamano().nombre.charAt(0)) + q.tamano().nombre.substring(1) : b.marcas.containsKey("vende") ? "Vende " + b.marcas.get("vende") : "A " + Vecindad.plaza(q) + " m de la plaza";
		p.desde("fina_12", de, tx, cy + 13, der - tx, ARGB.srgbLerp(Math.max(e, s), VentanaPropia.ACOMPANA, VentanaPropia.BLANCO));
	}
}
