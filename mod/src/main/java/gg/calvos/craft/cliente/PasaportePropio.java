package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.util.ARGB;

/** El pasaporte: un cuadernillo abierto con doce sellos y, debajo, lo que se puede hacer con el elegido. */
final class PasaportePropio {
	private static final int ANCHO = 780, CAB = 66, PIE = 84, M = 16;
	private static final int PAPEL = 0xFFFFF6DC, PAPEL2 = 0xFFF4E3B8, TINTA = 0xFF3A2A18, TINTA2 = 0xFF8A7048;
	private static final String[] SECCION = {"Tu sitio", "La ciudad", "Ocio", "Aventura"};
	private static final int[] COLOR = {0xFF2C7F4C, 0xFF2459A6, 0xFFAE2F74, 0xFFB9571A};
	private static final float[] GIRO = {-.10F, .07F, -.05F, .09F, -.07F, .11F, -.06F, .08F, -.11F, .05F, -.08F, .10F};

	private final VentanaPropia ventana;
	private final Map<String, String> marcas;
	private Boton elegido;
	/** Lo que miden de alto las páginas: menos si la ventana del juego es pequeña. */
	private int paginas;

	PasaportePropio(VentanaPropia ventana, Map<String, String> marcas) {
		this.ventana = ventana;
		this.marcas = marcas;
	}

	private List<Boton> sellos() {
		return this.ventana.botones().stream().filter(b -> b.marcas.containsKey("sello")).toList();
	}

	private static boolean hecho(Boton b) {
		return b.marcas.containsKey("fecha");
	}

	boolean pulsar(Boton b) {
		if (b.marcas.containsKey("sello")) {
			this.elegido = b;
			return true;
		}
		if (b.marcas.containsKey("guia") && this.elegido != null) {
			this.elegido.elegir();
			return true;
		}
		return false;
	}

	float[] pintar(Pintor p, Boton salida) {
		List<Boton> l = this.sellos();
		int van = (int) l.stream().filter(PasaportePropio::hecho).count();
		boolean completo = van == l.size();
		if (this.elegido == null) {
			this.elegido = l.stream().filter(b -> b.marcas.containsKey("siguiente")).findFirst().orElse(l.getLast());
		}
		int w = Math.min(p.ancho - 32, ANCHO), aire = p.alto < 516 ? 7 : M;
		this.paginas = p.alto < 516 ? 298 : 314;
		int h = CAB + aire + this.paginas + aire * 3 / 4 + PIE + aire;
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F);
		Tinte t = completo ? Tinte.ORO : Tinte.ROJO;
		VentanaPropia.tintar(t);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, (completo ? "tesoro" : "ciudad") + "_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, x, y, w, van, l.size(), completo, salida);
		this.libro(p, x + M, y + CAB + aire, w - 2 * M, l, completo);
		this.pie(p, x + M, y + h - aire - PIE, w - 2 * M, completo);
		return new float[] {x, y, w, h};
	}

	private void cabecera(Pintor p, float x, float y, float w, int van, int de, boolean completo, Boton salida) {
		float der = x + w - M;
		if (salida != null) {
			// Como en las demás ventanas: la flecha, a la izquierda; el aspa, a la derecha.
			boolean vuelve = salida.marcas.containsKey("volver");
			float sx = vuelve ? x + 14 : der - 32, k = salida.hundido;
			salida.visible = true;
			this.ventana.colocar(salida, sx, y + 17, 32, 32);
			p.caja(sx + k, y + 17 + k, 32 - 2 * k, 32 - 2 * k, 8, ARGB.srgbLerp(salida.sobre, 0x90081024, 0xC8081024));
			p.borde(sx + k, y + 17 + k, 32 - 2 * k, 32 - 2 * k, 8, 1, ARGB.srgbLerp(salida.sobre, 0x38FFFFFF, 0xA0FFFFFF));
			p.icono(vuelve ? "flecha" : "cerrar", sx + 16, y + 33, 14, 0xFFFFFFFF);
			x += vuelve ? 36 : 0;
		}
		p.figura(completo ? "pasaporte_oro" : "pasaporte", x + 14, y - 6, 74);
		float px = x + 98 + p.mide("gruesa_18", "Pasaporte") + 12;
		p.texto("gruesa_18", "Pasaporte", x + 98, y + 30, 0xFFFFFFFF);
		p.caja(px, y + 15, 1, 18, 0, 0x80FFFFFF);
		p.texto("gruesa_13", van + " de " + de + " sellos", px + 12, y + 29, VentanaPropia.ORO);
		p.texto("fina_12", this.marcas.get("pasaporte"), x + 98, y + 49, 0xFFFFE9DC);
		// Al pie de la cabecera, un tramo por sello: dorado, si ya lo tiene.
		x = der + M - w;
		float cada = w / de;
		p.juntar();
		for (int i = 0; i < de; i++) {
			p.caja(x + i * cada + .5F, y + CAB - 4, cada - 1, 4, 0, i < van ? 0xFFFFCC4D : 0x48000000);
		}
		p.separar();
	}

	private void libro(Pintor p, float x, float y, float w, List<Boton> l, boolean completo) {
		// La tapa asoma por los bordes y, encima, el canto de las hojas.
		int tapa = completo ? 0xFFB57A18 : 0xFF6E1F2C, tapa2 = completo ? 0xFF7E500C : 0xFF451019;
		p.caja(x - 1, y + 3, w + 2, this.paginas + 2, 10, 0x70000000);
		p.caja(x, y, w, this.paginas, 9, tapa, tapa2, false);
		p.borde(x + 1.5F, y + 1.5F, w - 3, this.paginas - 3, 8, 1, completo ? 0xFFFFE9A6 : 0xFFD9A24A);
		float hoja = (w - 16) / 2, hy = y + 7, hh = this.paginas - 14, medio = x + w / 2;
		for (int i = 2; i >= 0; i--) {
			int c = i == 0 ? PAPEL : ARGB.srgbLerp(.12F * i, PAPEL2, 0xFF6B5024);
			p.caja(x + 8 - 1.6F * i, hy + i, hoja, hh, 4, c, i == 0 ? PAPEL2 : c, false);
			p.caja(medio + 1.6F * i, hy + i, hoja, hh, 4, c, i == 0 ? PAPEL2 : c, false);
		}
		for (int lado = 0; lado < 2; lado++) {
			float px = lado == 0 ? x + 8 : medio;
			p.recortar(px, hy, hoja, hh);
			// El dibujo de seguridad: ondas muy finas, como en los de verdad.
			p.juntar();
			for (int i = 0; i < 18; i++) {
				float r = 24 + i * 16;
				p.borde(px + hoja / 2 - r, hy + hh / 2 - r, 2 * r, 2 * r, r, 1, 0x18B07A2A);
			}
			p.separar();
			p.sinRecortar();
		}
		// El lomo, con su costura.
		p.caja(medio - 26, hy, 26, hh, 0, 0x00000000, 0x4A5A3A10, true);
		p.caja(medio, hy, 26, hh, 0, 0x3A5A3A10, 0x00000000, true);
		p.juntar();
		for (float s = hy + 10; s < hy + hh - 10; s += 15) {
			p.caja(medio - .8F, s, 1.6F, 8, .8F, 0x88B08A4A);
		}
		p.separar();
		float alto = hh / 2;
		for (int s = 0; s < 4; s++) {
			float sx = (s < 2 ? x + 8 : medio) + 14, sy = hy + s % 2 * alto, sw = hoja - 28;
			List<Boton> suyos = l.subList(s * 3, s * 3 + 3);
			long van = suyos.stream().filter(PasaportePropio::hecho).count();
			String cuenta = van + " de 3";
			p.texto("gruesa_13", SECCION[s], sx, sy + 20, COLOR[s]);
			p.texto("gruesa_10", cuenta, sx + sw - p.mide("gruesa_10", cuenta), sy + 19, van == 3 ? COLOR[s] : TINTA2);
			float lx = sx + p.mide("gruesa_13", SECCION[s]) + 9, fin = sx + sw - p.mide("gruesa_10", cuenta) - 9;
			p.caja(lx, sy + 15, fin - lx, 1, 0, ARGB.color(90, COLOR[s]));
			float cada = sw / 3;
			for (int i = 0; i < 3; i++) {
				this.sello(p, suyos.get(i), s * 3 + i, sx + cada * i, sy + 27, cada, alto - 30, COLOR[s]);
			}
		}
	}

	private void sello(Pintor p, Boton b, int n, float x, float y, float w, float h, int tinta) {
		b.visible = true;
		this.ventana.colocar(b, x + 2, y, w - 4, h);
		boolean este = b == this.elegido, sigue = b.marcas.containsKey("siguiente"), hecho = hecho(b);
		if (este || b.sobre > .02F) {
			int a = este ? 255 : Math.round(150 * b.sobre);
			p.caja(x + 2, y, w - 4, h - 2, 8, ARGB.color(a * 26 / 255, 0xFF7A4A10));
			p.borde(x + 2, y, w - 4, h - 2, 8, este ? 1.5F : 1, ARGB.color(a * (este ? 150 : 90) / 255, 0xFF9A6A20));
		}
		float r = Math.min(43, (h - 34) / 2), cx = x + w / 2, cy = y + 4 + r + b.hundido;
		String figura = b.marcas.get("sello");
		if (hecho) {
			p.girar(cx, cy, 1, GIRO[n]);
			p.caja(-r, -r, 2 * r, 2 * r, r, ARGB.color(30, tinta));
			p.borde(-r, -r, 2 * r, 2 * r, r, 3, ARGB.color(225, tinta));
			p.borde(-r + 5, -r + 5, 2 * r - 10, 2 * r - 10, r - 5, 1, ARGB.color(170, tinta));
			p.figura(figura, -28, -35, 56);
			// La fecha, en una banda que cruza el sello.
			p.caja(-r - 4, 17, 2 * r + 8, 17, 3, tinta);
			p.borde(-r - 2, 19, 2 * r + 4, 13, 2, .8F, 0x88FFFFFF);
			String f = b.marcas.get("fecha");
			p.texto("gruesa_10", f, -p.mide("gruesa_10", f) / 2F, 29.3F, 0xFFFFF9E8);
			// La tinta no llega a todas partes.
			Random azar = new Random(n * 31L + 5);
			p.juntar();
			for (int i = 0; i < 16; i++) {
				double a = azar.nextDouble() * Math.PI * 2;
				float q = r - 1.5F - azar.nextFloat() * 1.5F, lado = 1 + azar.nextFloat() * 1.6F;
				p.caja((float) Math.cos(a) * q - lado / 2, (float) Math.sin(a) * q - lado / 2, lado, lado, lado / 2, 0xE0FBEFCB);
			}
			p.separar();
			p.soltar();
		} else {
			if (sigue) {
				p.imagenDe("escena/brillo", cx - 70, cy - 70, 140, 0xB0FFC23C);
				p.caja(cx - r, cy - r, 2 * r, 2 * r, r, 0xFFFFF9E4);
				p.borde(cx - r, cy - r, 2 * r, 2 * r, r, 3, 0xFFEFA92E);
				p.figura(figura, cx - 30, cy - 35, 60);
				// En una banda, como la fecha de los que ya están.
				String t = "Siguiente";
				p.caja(cx - r - 4, cy + 18, 2 * r + 8, 17, 3, 0xFFC97F12);
				p.caja(cx - r - 4, cy + 17, 2 * r + 8, 16.5F, 3, 0xFFFFD873, 0xFFF2AE38, false);
				p.texto("gruesa_10", t, cx - p.mide("gruesa_10", t) / 2F, cy + 29.3F, TINTA);
			} else {
				p.juntar();
				for (int i = 0; i < 34; i++) {
					p.girar(cx, cy, 1, (float) (Math.PI * 2 * i / 34));
					p.caja(-2.6F, -r, 5.2F, 1.8F, .9F, 0xB0B8995A);
					p.soltar();
				}
				p.separar();
				p.imagenDe("titulo/" + figura, cx - 28, cy - 28, 56, 0x629A7A48);
			}
		}
		String nombre = VentanaPropia.plano(b.getMessage());
		p.centrado("gruesa_10", nombre, cx, y + 4 + 2 * r + 19, w - 4, hecho || sigue ? TINTA : TINTA2);
	}

	private void pie(Pintor p, float x, float y, float w, boolean completo) {
		Boton b = this.elegido;
		boolean hecho = hecho(b);
		VentanaPropia.hueco(p, x, y, w, PIE);
		VentanaPropia.posada(p, b.marcas.get("sello"), x + 46, y + PIE / 2F, 62, 0);
		float tx = x + 92, derecha = x + w - 14;
		Boton guia = this.ventana.botones().stream().filter(q -> q.marcas.containsKey("guia")).findFirst().orElse(null);
		if (guia != null) {
			guia.visible = !hecho;
			if (!hecho) {
				VentanaPropia.dorado(p, derecha - 150, y + 21, 150, 44, guia.sobre, guia.hundido);
				this.ventana.colocar(guia, derecha - 150, y + 21, 150, 44);
				String t = b.marcas.containsKey("guiado") ? "Quitar la guía" : VentanaPropia.plano(guia.getMessage());
				p.texto("gruesa_13", t, derecha - 75 - p.mide("gruesa_13", t) / 2F, y + 46.5F + 2 * guia.hundido, VentanaPropia.TINTA);
				derecha -= 166;
			}
		}
		p.texto("gruesa_18", b.marcas.getOrDefault("largo", VentanaPropia.plano(b.getMessage())), tx, y + 27, 0xFFFFFFFF);
		p.texto("fina_12", p.recortar("fina_12", b.ayuda == null ? "" : b.ayuda, derecha - tx), tx, y + 47, VentanaPropia.ACOMPANA);
		List<String> premios = new ArrayList<>(List.of(b.marcas.getOrDefault("premio", "").split("\\|")));
		if (hecho) {
			premios.set(0, "Conseguido");
		}
		float px = tx;
		for (String q : premios) {
			if (q.isEmpty()) {
				continue;
			}
			if (px > tx) {
				p.caja(px + 9, y + 60, 1, 12, 0, VentanaPropia.LINEA);
				px += 19;
			}
			p.texto("gruesa_13", q, px, y + 71, hecho && q.equals("Conseguido") ? VentanaPropia.VERDE : VentanaPropia.ORO);
			px += p.mide("gruesa_13", q);
		}
	}
}
