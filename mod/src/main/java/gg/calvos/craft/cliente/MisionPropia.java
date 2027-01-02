package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * Un vecino y lo que encarga (juego/MenuMisiones.java): a la izquierda, él y lo que dice; a la derecha, el capítulo, lo que hay que hacer y la recompensa.
 * Si lo que toca es una pregunta, sus respuestas; y al terminar, cómo sigue la historia y lo que se recibe.
 */
final class MisionPropia extends MenuPropio {
	/** El botón de abajo, el rótulo de un apartado, lo que hay entre dos y una recompensa. */
	private static final float BOTON = 42, ROTULO = 20, ENTRE = 11, PREMIO = 48;
	/** Lo que mide de alto una tarea, como poco y como mucho. */
	private static final float TAREA = 25, TAREA2 = 34;
	private static final int PAPELILLOS = 46, CAEN = 5200;
	private static final int[] COLORES = {0xFFFFCC4D, 0xFFF77575, 0xFF58C47A, 0xFF6EB6FF, 0xFFD58CFF, 0xFFFFFFFF};

	private final int color;
	private final AvatarRenderState vecino;
	private Figura figura;
	private final float alto;
	private Boton hacer, sigue, tienda;

	MisionPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.color = 0xFF000000 | this.cuanto("color");
		this.vecino = vecino(marcas.get("quien"));
		this.alto = alto(marcas.get("quien"));
	}

	private void preparar() {
		if (this.hacer == null) {
			this.hacer = this.nuevo("Hacer", () -> this.tocar("hacer", 0));
			this.sigue = this.nuevo("Seguir", () -> this.tocar("sigue", 0));
			this.tienda = this.nuevo("Tienda", () -> this.tocar("tienda", 0));
		}
	}

	@Override
	boolean alPulsar(Boton b) {
		if (b.marcas.get("pieza").startsWith("respuesta")) {
			this.tocar(b.marcas.get("pieza"), 0);
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .36F), 276, 330);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.AZUL);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "barrio_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "vecino/" + this.marcas.get("quien"), VentanaPropia.plano(this.ventana.getTitle()), this.marcas.get("oficio"), x, y, w, salida);
		this.girar();
		boolean vende = this.hay("tienda");
		this.escena(p, x + M, arriba, izq, alto - (vende ? BOTON + 8 : 0));
		if (vende) {
			this.macizo(p, this.tienda, Color.OTRO, "Entrar en su tienda", x + M, arriba + alto - BOTON, izq, BOTON);
		}
		if (this.hay("cobro")) {
			this.terminado(p, dx, arriba, dw, alto);
		} else if (this.hay("pregunta")) {
			this.pregunta(p, dx, arriba, dw, alto);
		} else {
			this.encargo(p, dx, arriba, dw, alto);
		}
		return new float[] {x, y, w, h};
	}

	// ---- El vecino ----

	/** De cintura para arriba, como cuando se habla con alguien. */
	private void escena(Pintor p, float x, float y, float w, float h) {
		this.escena = new float[] {x, y, w, h};
		float medio = x + w / 2, bloque = Math.min(w * .48F, (h - 96) / (this.alto - .62F)), pies = y + h + .62F * bloque;
		ciudad(p, x, y, w, h, medio, y + h * .80F, pies, bloque, this.color);
		if (this.hay("cobro")) {
			papelillos(p, x, y, w, h, this.ventana.lleva());
		}
		if (this.vecino != null) {
			this.personaje(p, this.vecino, x, y, w, h, medio, pies, bloque, 0, this.vuelta(), true);
		}
		p.caja(x + 1, y + h - 46, w - 2, 46, 12, ARGB.color(0, 0xFF0B0E20), 0xB00B0E20, false);
		this.bocadillo(p, this.marcas.get("habla"), x + 14, y + 12, w - 28, pies - this.alto * bloque - 10 - y - 12, medio, 0);
		enmarcar(p, x, y, w, h, this.color);
	}

	/** Al completar algo, caen papelillos de colores. @param lleva cuánto hace, en milisegundos */
	private static void papelillos(Pintor p, float x, float y, float w, float h, long lleva) {
		for (int i = 0; i < PAPELILLOS; i++) {
			float t = (lleva - i * 31 % 900) / (float) CAEN * (1 + i * .377F % .8F);
			if (t <= 0 || t >= 1) {
				continue;
			}
			float cx = x + w * (i * .618F % 1) + 12 * Mth.sin(t * 9 + i * 1.7F), cy = y - 8 + (h + 16) * t, gira = Mth.abs(Mth.cos(t * 22 + i));
			p.caja(cx, cy, 5, 1 + 5 * gira, 0, ARGB.color(Math.round(255 * Math.min(1, (1 - t) * 4)), ARGB.srgbLerp(.35F * gira, COLORES[i % COLORES.length], 0xFF000000)));
		}
	}

	// ---- El capítulo ----

	/** @param lineas las que se dejan para lo que se cuenta. @return dónde acaba */
	private float capitulo(Pintor p, float x, float y, float w, String cuenta, int lineas, int titulo) {
		float h = 56 + lineas * Parrafo.LINEA + 11, der = x + w - 14;
		VentanaPropia.hueco(p, x, y, w, h);
		int de = this.cuanto("de"), hechos = this.cuanto("hechos");
		p.texto("fina_12", this.marcas.get("cual"), x + 14, y + 20, ARGB.srgbLerp(.45F, this.color, 0xFFFFFFFF));
		if (de > 0 && de <= 6) {
			puntos(p, hechos, de, true, der - de * 14 + 5, y + 11, 9, 14);
		}
		p.desde("gruesa_18", this.marcas.get("titulo"), x + 14, y + 42, w - 28, titulo);
		this.explicacion.pintar(p, cuenta, x + 13, y + 52, w - 26, lineas, false, VentanaPropia.BLANCO);
		return y + h;
	}

	private int lineas(Pintor p, String cuenta, float w, int mas) {
		return Math.clamp(Parrafo.lineas(p, cuenta, w - 26), 2, mas);
	}

	private void encargo(Pintor p, float x, float y, float w, float h) {
		String cuenta = this.marcas.get("cuenta");
		List<Boton> tareas = this.piezas().stream().filter(b -> b.marcas.get("pieza").startsWith("paso")).toList();
		float abajo = y + h - BOTON, premio = abajo - ENTRE - PREMIO, cy = this.capitulo(p, x, y, w, cuenta, this.lineas(p, cuenta, w, 4), VentanaPropia.BLANCO) + ENTRE;
		VentanaPropia.seccion(p, "Qué hay que hacer", x, cy + 11, w);
		cy += ROTULO;
		float libre = premio - ROTULO - ENTRE - cy, alto = Mth.clamp((libre + 5) / Math.max(1, tareas.size()) - 5, TAREA, TAREA2);
		for (int i = 0; i < tareas.size(); i++) {
			this.tarea(p, tareas.get(i), x, cy + i * (alto + 5), w, alto);
		}
		if (this.hay("avisa")) {
			// Se pregunta donde se ha pulsado.
			float an = (w - 8) / 2, ay = premio - ROTULO + 4, ah = PREMIO + ROTULO - 4;
			VentanaPropia.hueco(p, x, ay, w, ah);
			p.centrado("gruesa_15", this.cuanto("de") == 0 ? "¿Dejar el recado?" : "¿Dejar la misión?", x + w / 2, ay + ah / 2 - 3, w - 28, VentanaPropia.BLANCO);
			p.centrado("fina_12", this.marcas.get("avisa"), x + w / 2, ay + ah / 2 + 15, w - 28, VentanaPropia.SUAVE);
			this.macizo(p, this.sigue, Color.OTRO, "No, seguir", x, abajo, an, BOTON);
			this.accion(p, this.hacer, this.marcas.get("hacer"), x + an + 8, abajo, an, BOTON);
		} else {
			VentanaPropia.seccion(p, "Recompensa", x, premio - ROTULO + 11, w);
			this.recompensa(p, this.cuanto("paga"), this.cuanto("de") == 0 ? "Por este recado" : "Por este capítulo", x, premio, w);
			this.accion(p, this.hacer, this.marcas.get("hacer"), x, abajo, w, BOTON);
		}
	}

	/** Hecha, la que toca o una por descubrir. */
	private void tarea(Pintor p, Boton b, float x, float y, float w, float h) {
		Map<String, String> m = b.marcas;
		int marca = Integer.parseInt(m.get("marca"));
		float cy = y + h / 2, cx = x + 17, der = x + w - 12;
		boolean toca = marca == 1;
		p.caja(x, y, w, h, 8, toca ? VentanaPropia.CARTA2 : VentanaPropia.CARTA, toca ? VentanaPropia.CARTA : ARGB.srgbLerp(.25F, VentanaPropia.CARTA, VentanaPropia.PANEL2), false);
		p.borde(x, y, w, h, 8, 1, toca ? 0x90FFCC4D : 0x1CFFFFFF);
		if (marca == 2) {
			p.caja(cx - 7.5F, cy - 7.5F, 15, 15, 7.5F, 0xFF1E7A43);
			p.borde(cx - 7.5F, cy - 7.5F, 15, 15, 7.5F, 1, 0xFF9AF0B4);
			p.icono("hecho", cx, cy, 8, 0xFFFFFFFF);
		} else if (toca) {
			p.caja(cx - 7.5F, cy - 7.5F, 15, 15, 7.5F, 0xFFFFDC7C, 0xFFF2AE38, false);
			p.flecha(cx + .5F, cy, 9, 90, VentanaPropia.TINTA);
		} else {
			p.borde(cx - 7.5F, cy - 7.5F, 15, 15, 7.5F, 1, 0x50FFFFFF);
			p.centrado("gruesa_10", "?", cx, cy + 3.8F, 14, 0x80FFFFFF);
		}
		String lleva = m.get("lleva");
		if (lleva != null) {
			float an = p.mide("gruesa_10", lleva);
			p.texto("gruesa_10", lleva, der - an, cy + 3.8F, marca == 2 ? VentanaPropia.VERDE : toca ? VentanaPropia.ORO : VentanaPropia.SUAVE);
			der -= an + 10;
			float va = Integer.parseInt(m.get("lleno")) / 100F;
			if (toca && va > 0) {
				barra(p, der - 74, cy - 3, 74, 6, va, VentanaPropia.ORO);
				der -= 84;
			}
		}
		float tx = x + 33;
		ItemStack i = this.objeto(b);
		if (!i.isEmpty()) {
			p.objeto(i, tx + 10, cy, 20);
			tx += 27;
		}
		p.desde("gruesa_13", nombre(b), tx, cy + 4.5F, der - tx, marca == 2 ? 0xC0FFFFFF & VentanaPropia.VERDE | 0xFF000000 : toca ? VentanaPropia.BLANCO : VentanaPropia.APAGADO);
	}

	private Boton pieza(String cual) {
		return this.piezas().stream().filter(b -> b.marcas.get("pieza").equals(cual)).findFirst().orElse(null);
	}

	private void recompensa(Pintor p, int paga, String por, float x, float y, float w) {
		Boton regalo = this.pieza("regalo");
		float uno = regalo == null ? w : Math.round(w * .32F);
		paga(p, por, paga, x, y, uno, PREMIO);
		if (regalo != null) {
			this.regalo(p, regalo, this.objeto(regalo), nombre(regalo), regalo.ayuda, regalo.marcas.containsKey("ya"), x + uno + 8, y, w - uno - 8, PREMIO);
		}
	}

	// ---- La pregunta ----

	private void pregunta(Pintor p, float x, float y, float w, float h) {
		String pregunta = this.marcas.get("pregunta");
		List<Boton> l = new ArrayList<>(this.piezas().stream().filter(b -> b.marcas.get("pieza").startsWith("respuesta")).toList());
		float cy = this.capitulo(p, x, y, w, pregunta, this.lineas(p, pregunta, w, 4), VentanaPropia.BLANCO) + ENTRE;
		VentanaPropia.seccion(p, "Elige una respuesta", x, cy + 11, w);
		cy += ROTULO;
		float alto = Math.min(62, (y + h - cy - 9 * (l.size() - 1)) / l.size());
		for (int i = 0; i < l.size(); i++) {
			Boton b = l.get(i);
			float ry = cy + i * (alto + 9), s = b.sobre, k = 2 * b.hundido;
			b.visible = true;
			this.ventana.colocar(b, x, ry, w, alto);
			VentanaPropia.tarjeta(p, x, ry, w, alto, VentanaPropia.CARTA, VentanaPropia.CARTA2, VentanaPropia.FILO, s, b.hundido);
			float my = ry + (alto - 3) / 2 + k;
			p.caja(x + 12, my - 14, 28, 28, 8, ARGB.srgbLerp(s, VentanaPropia.HUNDIDA, 0xFFFFDC7C), ARGB.srgbLerp(s, VentanaPropia.HUNDIDA, 0xFFF2AE38), false);
			p.borde(x + 12, my - 14, 28, 28, 8, 1, ARGB.srgbLerp(s, VentanaPropia.LINEA, 0xFFFFEDB4));
			p.centrado("gruesa_15", String.valueOf((char) ('A' + i)), x + 26, my + 5.5F, 26, ARGB.srgbLerp(s, VentanaPropia.BLANCO, VentanaPropia.TINTA));
			p.desde("gruesa_15", nombre(b), x + 54, my + 5.5F, w - 68, VentanaPropia.BLANCO);
		}
	}

	// ---- Lo que se recibe ----

	private void terminado(Pintor p, float x, float y, float w, float h) {
		String cuenta = this.marcas.get("cuenta");
		Boton regalo = this.pieza("regalo");
		boolean fin = regalo != null && regalo.marcas.containsKey("ya");
		float abajo = y + h - BOTON, cy = this.capitulo(p, x, y, w, cuenta, this.lineas(p, cuenta, w, 6), fin ? VentanaPropia.ORO : VentanaPropia.VERDE) + ENTRE;
		VentanaPropia.seccion(p, "Has recibido", x, cy + 11, w);
		cy += ROTULO;
		float libre = abajo - ENTRE - cy;
		if (fin) {
			// El regalo, a la vista entero y tan grande como las monedas.
			float uno = Math.round(w * .4F), otro = w - uno - 8;
			this.monedas(p, x, cy, uno, libre);
			this.estreno(p, regalo, x + uno + 8, cy, otro, libre);
		} else if (regalo != null) {
			float alto = Math.min(110, libre - PREMIO - 8);
			this.monedas(p, x, cy, w, alto);
			this.regalo(p, regalo, this.objeto(regalo), nombre(regalo), regalo.ayuda, false, x, cy + alto + 8, w, PREMIO);
		} else {
			this.monedas(p, x, cy, w, Math.min(130, libre));
		}
		this.accion(p, this.hacer, this.marcas.get("hacer"), x, abajo, w, BOTON);
	}

	/** Las que se cobran, en grande y contando hasta las que son. */
	private void monedas(Pintor p, float x, float y, float w, float h) {
		float va = Mth.clamp((this.ventana.lleva() - 150) / 700F, 0, 1), cy = y + h / 2;
		int todas = this.cuanto("cobro"), cuantas = Math.round(todas * (1 - (1 - va) * (1 - va) * (1 - va)));
		this.brillo(p, x, y, w, h, Math.round(90 + 60 * Mth.sin(va * Mth.PI)));
		float letra = Math.min(38, h * .46F), mas = letra * .5F, an = Monedas.todo(todas, letra) + mas + letra * .2F, mx = x + (w - an) / 2, grueso = letra * .17F;
		p.caja(mx, cy - grueso / 2, mas, grueso, grueso / 2, VentanaPropia.ORO);
		p.caja(mx + (mas - grueso) / 2, cy - mas / 2, grueso, mas, grueso / 2, VentanaPropia.ORO);
		Monedas.fijas(p, cuantas, mx + an, cy + letra * .455F, letra);
	}

	private void brillo(Pintor p, float x, float y, float w, float h, int luz) {
		int halo = Math.round(h * 2.2F);
		VentanaPropia.hueco(p, x, y, w, h);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		p.imagenDe("escena/brillo", x + (w - halo) / 2F, y + (h - halo) / 2F, halo, halo, ARGB.color(luz + Math.round(12 * Mth.sin(Util.getMillis() / 500F)), 0xFFFF9D1A));
		p.sinRecortar();
	}

	/** El regalo de la historia, recién recibido. */
	private void estreno(Pintor p, Boton b, float x, float y, float w, float h) {
		float va = Mth.clamp((this.ventana.lleva() - 350) / 400F, 0, 1), s = 1 - (1 - va) * (1 - va), medio = x + w / 2, abajo = y + h - 42;
		this.brillo(p, x, y, w, h, Math.round(70 + 40 * s));
		p.borde(x, y, w, h, 9, 1, 0xC0FFCC4D);
		ItemStack i = this.objeto(b);
		if (this.figura == null) {
			this.figura = new Figura(i);
		}
		if (this.figura.medidas != null && s > 0) {
			double ancho = Math.hypot(this.figura.medidas.getXsize(), this.figura.medidas.getZsize()), alto = this.figura.medidas.getYsize();
			float bloque = (float) Math.min((w - 40) / ancho, (abajo - y - 16) / (alto + .35 * ancho)) * (.7F + .3F * s);
			this.pieza(p, this.figura, x + 1, y + 1, w - 2, h - 2, medio, (y + abajo) / 2 + 4, (float) this.figura.medidas.getCenter().y, bloque, 18, Util.getMillis() / 22F % 360);
		}
		p.centrado("gruesa_13", nombre(b), medio, abajo + 14, w - 20, VentanaPropia.ORO);
		p.centrado("fina_10", b.ayuda, medio, abajo + 28, w - 20, VentanaPropia.VERDE);
		this.leer(b, i, x, y, w, h);
	}
}
