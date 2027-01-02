package gg.calvos.craft.cliente;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Una explicación dentro de un hueco ({@link VentanaPropia#hueco}). Si no cabe, se desplaza sola: espera a que se lea el principio, sube despacio, espera al final y vuelve a empezar. */
final class Parrafo {
	static final float LINEA = 14;
	private static final String LETRA = "fina_12";
	/** De la parte de arriba de una línea a su base, y lo que mide el fundido del borde por el que se pierde. */
	private static final float BASE = 10.5F, FUNDE = 9;
	/** Lo que sube en un segundo: una línea cada dos y medio, que es lo que se tarda en leerla. */
	private static final float RITMO = LINEA / 2.5F;
	/** Lo que espera al principio y al final, y lo que tarda en volver a empezar, en milisegundos. */
	private static final int ANTES = 3200, DESPUES = 3200, VUELVE = 200;

	private String texto = "";
	private float ancho;
	private long desde;
	private List<String> lineas = List.of();

	/** @param lineas las que se ven a la vez. @param centrado si, cuando son menos, van en el medio y no arriba */
	void pintar(Pintor p, String t, float x, float y, float w, int lineas, boolean centrado, int color) {
		if (!t.equals(this.texto)) {
			this.desde = Util.getMillis();
		}
		if (!t.equals(this.texto) || w != this.ancho) {
			this.texto = t;
			this.ancho = w;
			this.lineas = partir(p, t, w);
		}
		float h = lineas * LINEA, sobra = this.lineas.size() * LINEA - h;
		if (sobra <= 0) {
			this.escribir(p, x, centrado ? y - sobra / 2 : y, color);
			return;
		}
		float tarda = sobra / RITMO * 1000, ciclo = ANTES + tarda + DESPUES + VUELVE, lleva = Util.getMillis() - this.desde, va = lleva % ciclo;
		float u = Mth.clamp((va - ANTES) / tarda, 0, 1), sube = sobra * u * u * (3 - 2 * u), antes = p.alfa;
		p.recortar(x - 2, y, w + 4, h);
		p.alfa = antes * Math.min(1, Math.min((ciclo - va) / VUELVE, lleva < ciclo ? 1 : va / VUELVE));
		this.escribir(p, x, y - sube, color);
		int arriba = ARGB.srgbLerp(.35F, VentanaPropia.HUNDIDA, 0xFF000000), abajo = VentanaPropia.HUNDIDA;
		p.alfa = antes * Math.min(1, sube / 5);
		p.caja(x - 2, y, w + 4, FUNDE, 0, arriba, ARGB.color(0, arriba), false);
		p.alfa = antes * Math.min(1, (sobra - sube) / 5);
		p.caja(x - 2, y + h - FUNDE, w + 4, FUNDE, 0, ARGB.color(0, abajo), abajo, false);
		p.alfa = antes;
		p.sinRecortar();
	}

	/** Lo que se desliza en un segundo un renglón que no cabe. */
	private static final float DESLIZA = 22;

	/** Un solo renglón. Si no cabe, se desliza hacia el lado con las mismas pausas. @param lleva lo que lleva abierta su ventana, en milisegundos */
	static void enLinea(Pintor p, String letra, String t, float x, float base, float w, int color, long lleva) {
		float sobra = p.mide(letra, t) - w;
		if (sobra <= 0) {
			p.texto(letra, t, x, base, color);
			return;
		}
		float tarda = sobra / DESLIZA * 1000, ciclo = ANTES + tarda + DESPUES + VUELVE, va = lleva % ciclo;
		float u = Mth.clamp((va - ANTES) / tarda, 0, 1), antes = p.alfa;
		p.recortar(x, base - 16, w, 24);
		p.alfa = antes * Math.min(1, Math.min((ciclo - va) / VUELVE, lleva < ciclo ? 1 : va / VUELVE));
		p.texto(letra, t, x - sobra * u * u * (3 - 2 * u), base, color);
		p.alfa = antes;
		p.sinRecortar();
	}

	/** En cuántas líneas cabe. */
	static int lineas(Pintor p, String t, float ancho) {
		return t == null ? 0 : partir(p, t, ancho).size();
	}

	private void escribir(Pintor p, float x, float y, int color) {
		for (int i = 0; i < this.lineas.size(); i++) {
			p.texto(LETRA, this.lineas.get(i), x, y + i * LINEA + BASE, color);
		}
	}

	private static List<String> partir(Pintor p, String t, float ancho) {
		List<String> l = new ArrayList<>();
		for (String parrafo : t.split("\n")) {
			if (!parrafo.isBlank()) {
				l.addAll(p.partir(LETRA, parrafo.strip(), ancho, Integer.MAX_VALUE));
			}
		}
		return l;
	}
}
