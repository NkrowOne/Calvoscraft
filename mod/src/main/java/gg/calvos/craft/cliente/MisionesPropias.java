package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Las misiones (juego/MenuMisiones.java): a la derecha, los vecinos con una historia que contar y por dónde va cada una; a la izquierda, el que se mira, lo que dice y su siguiente capítulo.
 * Señalar a otro lo enseña, pulsarlo lo elige, y otro clic o el botón grande llevan hasta él.
 */
final class MisionesPropias extends MenuPropio {
	private static final int COLUMNAS = 5;
	/** El rótulo de encima, el recado en marcha, el ajuste de abajo y lo que hay entre dos cosas. */
	private static final float TITULO = 23, RECADO = 46, AJUSTE = 26, ENTRE = 7;
	/** Lo que mide la ficha y, en cada vecino, la parte del nombre. */
	private static final float FICHA = 184, PIE = 30;
	/** Cuándo se ve el objetivo en pantalla, en el orden del servidor. */
	private static final String[] OJO = {"Con cambios", "Siempre", "Nunca"};
	/** Una historia con más capítulos que estos lleva la cuenta en letra. */
	private static final int PUNTOS = 6;
	private static final int SEMANAL = 0xFFE3A93C;

	private final Map<String, AvatarRenderState> vecinos = new HashMap<>();
	private final List<Boton> ojo = new ArrayList<>();
	private Boton hacer;
	/** El último que se ha visto en la escena, y cuándo entró. */
	private Boton visto;
	private long entra;

	MisionesPropias(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
	}

	private void preparar() {
		if (this.hacer != null) {
			return;
		}
		this.hacer = this.nuevo("Hacer", () -> this.tocar(this.elegida.marcas.get("pieza"), 0));
		for (int k = 0; k < OJO.length; k++) {
			int cual = k;
			this.ojo.add(this.nuevo(OJO[k], () -> this.tocar("ojo", cual)));
		}
	}

	@Override
	boolean alPulsar(Boton b) {
		if (b == this.elegida && !b.marcas.get("hacer").startsWith("GRIS ")) {
			this.tocar(b.marcas.get("pieza"), 0);
		}
		this.elegida = b;
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		List<Boton> l = this.piezas();
		Boton mira = this.mira(l, this.marcas.get("elegido"));
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .39F), 300, 352);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.AZUL);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "barrio_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "vecinos", "Misiones", this.marcas.get("resumen"), x, y, w, salida);
		this.girar();
		this.escena(p, x + M, arriba, izq, alto - FICHA - 10, mira);
		this.ficha(p, x + M, arriba + alto - FICHA, izq, FICHA, mira);
		this.todos(p, dx, arriba, dw, alto - AJUSTE - 10, l);
		this.ajuste(p, dx, arriba + alto - AJUSTE, dw);
		return new float[] {x, y, w, h};
	}

	// ---- El que se mira ----

	private void escena(Pintor p, float x, float y, float w, float h, Boton mira) {
		if (mira != this.visto) {
			this.visto = mira;
			this.entra = Util.getMillis();
		}
		this.escena = new float[] {x, y, w, h};
		int luz = this.luz(color(mira));
		float medio = x + w * .74F, bloque = Math.min(h * .50F, w * .30F), pies = y + h + .58F * bloque;
		ciudad(p, x, y, w, h, medio, y + h * .78F, pies, bloque, luz);
		// Entra por la derecha.
		float va = Mth.clamp((Util.getMillis() - this.entra) / CAMBIA, 0, 1), falta = (1 - va) * (1 - va) * 26;
		AvatarRenderState s = this.vecinos.computeIfAbsent(mira.marcas.get("quien"), MenuPropio::vecino);
		if (s != null) {
			this.personaje(p, s, medio + falta - 1.2F * bloque, y, 2.4F * bloque, h, medio + falta, pies, bloque, 0, this.vuelta() - 14, true);
		}
		this.bocadillo(p, mira.marcas.get("habla"), x + 12, y + 12, medio - .62F * bloque - 12 - x, h - 24, medio, pies - 1.45F * bloque);
		enmarcar(p, x, y, w, h, luz);
	}

	private void ficha(Pintor p, float x, float y, float w, float h, Boton mira) {
		VentanaPropia.hueco(p, x, y, w, h);
		Map<String, String> m = mira.marcas;
		float tx = x + 14, an = w - 28;
		p.desde("gruesa_18", m.get("titulo"), tx, y + 26, an, VentanaPropia.BLANCO);
		p.desde("fina_12", (m.containsKey("serie") ? "Historia semanal" : nombre(mira)) + (m.get("cual").isEmpty() ? "" : " · " + m.get("cual")), tx, y + 42, an, ARGB.srgbLerp(.45F, color(mira), 0xFFFFFFFF));
		boolean lleva = m.containsKey("lleva");
		this.explicacion.pintar(p, mira.ayuda == null ? "" : mira.ayuda, x + 13, y + 50, w - 26, lleva ? 1 : 2, false, VentanaPropia.BLANCO);
		if (lleva) {
			avance(p, m, tx, y + 76, an);
		}
		float cy = y + 84, alto = 42, uno = m.containsKey("paga") ? m.containsKey("premio") ? 86 : an + 4 : 0;
		if (uno > 0) {
			paga(p, m.containsKey("aparte") ? "Por este recado" : "Este capítulo", Integer.parseInt(m.get("paga")), x + 12, cy, uno, alto);
		}
		if (m.containsKey("premio")) {
			boolean suyo = uno == 0 && en(mira, "hecha") && !(m.containsKey("serie") && !m.get("hechos").equals(m.get("de")));
			float rx = x + 12 + (uno > 0 ? uno + 7 : 0);
			this.regalo(p, null, this.objeto(mira), m.get("premio"), suyo ? "Tu regalo" : "Al completar la historia", suyo, rx, cy, x + w - 12 - rx, alto);
		}
		this.accion(p, this.hacer, m.get("hacer"), x + 12, y + h - 50, w - 24, 40);
	}

	// ---- Todos ----

	private void todos(Pintor p, float x, float y, float w, float h, List<Boton> l) {
		List<Boton> historias = l.stream().filter(b -> !b.marcas.containsKey("aparte")).toList();
		long vecinos = historias.stream().filter(b -> !b.marcas.containsKey("serie")).count();
		String van = this.marcas.get("hechas") + " de " + vecinos + " completadas";
		float ancho = p.mide("fina_12", van), cy = y + TITULO;
		VentanaPropia.seccion(p, "Historias de los vecinos", x, y + 12, w - ancho - 10);
		p.texto("fina_12", van, x + w - ancho, y + 12, VentanaPropia.SUAVE);
		for (Boton b : l) {
			if (b.marcas.containsKey("aparte")) {
				this.recado(p, b, x, cy, w, RECADO);
				cy += RECADO + ENTRE;
			}
		}
		int filas = Math.ceilDiv(historias.size(), COLUMNAS);
		float an = (w - ENTRE * (COLUMNAS - 1)) / COLUMNAS, al = (y + h - cy - ENTRE * (filas - 1)) / filas;
		for (int i = 0; i < historias.size(); i++) {
			if (historias.get(i) != this.elegida) {
				this.historia(p, historias.get(i), x + i % COLUMNAS * (an + ENTRE), cy + i / COLUMNAS * (al + ENTRE), an, al);
			}
		}
		int i = historias.indexOf(this.elegida); // Sale por delante de las demás.
		if (i >= 0) {
			this.historia(p, this.elegida, x + i % COLUMNAS * (an + ENTRE), cy + i / COLUMNAS * (al + ENTRE), an, al);
		}
	}

	/** El recado en marcha: no es de ninguna historia y va encima de todas. */
	private void recado(Pintor p, Boton b, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		Map<String, String> m = b.marcas;
		float e = this.destaca(b);
		if (e > .02F) {
			p.velo(x - 15, y - 9, w + 30, h + 24, ARGB.color(Math.round(200 * e), 0xFF000000));
		}
		VentanaPropia.tarjeta(p, x, y, w, h, ARGB.srgbLerp(e, VentanaPropia.CARTA, VentanaPropia.OTRO2), ARGB.srgbLerp(e, VentanaPropia.CARTA2, VentanaPropia.OTRO), VentanaPropia.FILO, Math.max(e, b.sobre), b.hundido);
		p.imagenDe("vecino/" + m.get("quien"), x + 8, y + 1, Math.round(h - 4), 0xFFFFFFFF);
		float tx = x + h + 14, der = x + w - 14 - this.chapa(p, m.get("estado"), x + w - 12, y + h / 2 - 9, true);
		p.desde("gruesa_13", "Recado de " + m.get("corto") + ": " + m.get("titulo"), tx, y + 20, der - tx, VentanaPropia.BLANCO);
		Parrafo.enLinea(p, "fina_12", (b.ayuda == null ? "" : b.ayuda) + (m.containsKey("lleva") ? " · " + m.get("lleva") : ""), tx, y + 35, der - tx, ARGB.srgbLerp(e, VentanaPropia.SUAVE, VentanaPropia.BLANCO), this.ventana.lleva());
	}

	private void historia(Pintor p, Boton b, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		Map<String, String> m = b.marcas;
		boolean serie = m.containsKey("serie"), hecha = en(b, "hecha");
		float e = this.destaca(b), s = Math.max(b.sobre, e);
		x -= 4 * e;
		y += 1.5F * b.hundido - 4 * e;
		w += 8 * e;
		h += 8 * e;
		float cara = h - PIE;
		int c = serie ? SEMANAL : color(b), halo = Math.round(cara * 1.5F);
		if (e > .02F) {
			p.velo(x - 16, y - 8, w + 32, h + 28, ARGB.color(Math.round(235 * e), 0xFF000000));
		}
		p.caja(x, y + 2, w, h, 9, 0x60000000);
		p.caja(x, y, w, h, 9, ARGB.srgbLerp(.16F + .16F * s + .14F * e, c, 0xFFFFFFFF), ARGB.srgbLerp(.30F - .2F * e, c, 0xFF0A1026), false);
		p.recortar(x + 1, y + 1, w - 2, cara);
		p.imagenDe("escena/brillo", x + w / 2 - halo / 2F, y + cara * .52F - halo / 2F, halo, halo, ARGB.color(Math.round(84 + 70 * s), 0xFFFFFFFF));
		int lado = Math.round((cara - 1) * (1 + .06F * s));
		p.imagenDe("vecino/" + m.get("quien"), x + w / 2 - lado / 2F, y + cara + 1 - lado, lado, 0xFFFFFFFF);
		p.sinRecortar();
		int fondo = ARGB.srgbLerp(e, ARGB.srgbLerp(.74F, c, 0xFF0A1026), ARGB.srgbLerp(.28F, encendido(c), 0xFF0A1026));
		p.caja(x, y + cara, w, PIE, 9, fondo);
		p.caja(x, y + cara, w, 10, 0, fondo);
		p.caja(x, y + cara, w, 1, 0, 0x30FFFFFF);
		p.centrado("gruesa_13", m.get("corto"), x + w / 2, y + cara + 14, w - 8, VentanaPropia.BLANCO);
		int hechos = Integer.parseInt(m.get("hechos")), de = Integer.parseInt(m.get("de"));
		if (de > PUNTOS) {
			p.centrado("fina_10", hechos + " de " + de, x + w / 2, y + cara + 25, w - 8, 0xC8FFFFFF);
		} else {
			puntos(p, hechos, de, !hecha && !en(b, "nueva"), x + w / 2 - (de * 9 - 3) / 2F, y + cara + 18, 6, 9);
		}
		if (hecha) {
			hecho(p, x + w - 12.5F, y + 12.5F, 15);
		}
		this.chapa(p, m.get("estado"), x + 5, y + 5, false);
		if (s > .02F) {
			p.borde(x, y, w, h, 9, 1, ARGB.color(Math.round((200 - 90 * e) * s), 0xFFFFFFFF));
		}
	}

	/** Lo que pasa con la que está en marcha. @param derecha si «x» es donde acaba. @return lo que ocupa */
	private float chapa(Pintor p, String estado, float x, float y, boolean derecha) {
		String t = estado.equals("curso") ? "En curso" : estado.equals("lista") ? "Por entregar" : null;
		if (t == null) {
			return 0;
		}
		float an = p.mide("gruesa_10", t) + 12, cx = derecha ? x - an : x;
		p.caja(cx, y + 1, an, 17, 6, 0x70000000);
		p.caja(cx, y, an, 17, 6, 0xFFFFDC7C, 0xFFF2AE38, false);
		p.texto("gruesa_10", t, cx + 6, y + 12, VentanaPropia.TINTA);
		return an + 8;
	}

	// ---- El ajuste ----

	private void ajuste(Pintor p, float x, float y, float w) {
		float[] an = new float[OJO.length];
		float suma = 0;
		for (int k = 0; k < an.length; k++) {
			an[k] = p.mide("gruesa_13", OJO[k]) + 24;
			suma += an[k];
		}
		float sx = x + w - suma;
		p.desde("gruesa_13", "Objetivo en pantalla", x + 2, y + AJUSTE / 2 + 4.5F, sx - x - 12, VentanaPropia.CIELO);
		p.caja(sx, y, suma, AJUSTE, 8, VentanaPropia.HUNDIDA);
		p.borde(sx, y, suma, AJUSTE, 8, 1, VentanaPropia.LINEA);
		for (int k = 0; k < an.length; k++) {
			Boton b = this.ojo.get(k);
			boolean esta = k == this.cuanto("ojo");
			b.visible = true;
			this.ventana.colocar(b, sx, y, an[k], AJUSTE);
			if (esta) {
				p.caja(sx + 2, y + 2, an[k] - 4, AJUSTE - 4, 6, VentanaPropia.OTRO, VentanaPropia.OTRO2, false);
				p.borde(sx + 2, y + 2, an[k] - 4, AJUSTE - 4, 6, 1, VentanaPropia.FILO_BOTON);
			}
			p.centrado("gruesa_13", OJO[k], sx + an[k] / 2, y + AJUSTE / 2 + 4.5F, an[k] - 8, esta ? VentanaPropia.ORO : ARGB.srgbLerp(b.sobre, VentanaPropia.SUAVE, 0xFFFFFFFF));
			sx += an[k];
		}
	}
}
