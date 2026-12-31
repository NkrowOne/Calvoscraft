package gg.calvos.craft.cliente;

import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Boceto;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Las monedas que se tienen: una moneda y las cifras de oro, a su altura (herramientas/generar_monedas.py).
 * Si han cambiado desde la última vez que se vieron, la cuenta corre hasta la nueva.
 */
final class Monedas {
	private static final JsonObject DATOS = Boceto.json("monedas_oro.json"), ANCHOS = DATOS.getAsJsonObject("anchos");
	/** Cuántas veces es la moneda más ancha que alta y cuántas más alta que las cifras. */
	private static final float FORMA = DATOS.getAsJsonArray("moneda_ventana").get(0).getAsFloat(), MAS = DATOS.getAsJsonArray("moneda_ventana").get(1).getAsFloat();
	/** Cuánto se montan unas cifras sobre otras, para que el contorno sea uno, cuánto ocupa el espacio de los millares y cuánto separa la moneda del número. */
	private static final float JUNTAS = .02F, HUECO = .22F, SEPARA = .30F;
	private static final int CORRE = 700, ENTRE = 5200, OLA = 620;
	private static int visto = -1, antes;
	private static long cambio;

	private Monedas() {
	}

	/** @return la cantidad que dice ese texto («12 345»), o -1 si no es solo una cantidad */
	static int leer(String t) {
		String n = t.replaceAll("[\\s\\u00A0\\u202F.]", "");
		return n.matches("\\d{1,9}") ? Integer.parseInt(n) : -1;
	}

	/** Millares separados con un espacio a partir de cinco cifras, como en los textos. */
	private static String escrito(int n) {
		return n > 99_999_999 ? n / 1_000_000 + " M" : n < 10_000 ? String.valueOf(n) : escrito0(n / 1000) + " " + String.format("%03d", n % 1000);
	}

	private static String escrito0(int n) {
		return n < 1000 ? String.valueOf(n) : n / 1000 + " " + String.format("%03d", n % 1000);
	}

	private static float ancho(char c, float alto) {
		return c == ' ' ? HUECO * alto : (ANCHOS.get(String.valueOf(c)).getAsFloat() - JUNTAS) * alto;
	}

	static float mide(int cuantas, float alto) {
		float w = JUNTAS * alto;
		for (char c : escrito(cuantas).toCharArray()) {
			w += ancho(c, alto);
		}
		return w;
	}

	/** Lo que ocupan juntos la moneda y el número. */
	static float todo(int cuantas, float alto) {
		return FORMA * MAS * alto + SEPARA * alto + mide(cuantas, alto);
	}

	/** La moneda a la izquierda y el número a la derecha, acabados en ese punto y apoyados en esa altura. @param sobre de 0 a 1, si se pulsa y está el ratón encima */
	static void pintar(Pintor p, int cuantas, float derecha, float suelo, float alto, float sobre) {
		long t = Util.getMillis();
		if (visto != cuantas) {
			antes = visto < 0 ? cuantas : visto;
			visto = cuantas;
			cambio = t;
		}
		float va = Mth.clamp((t - cambio) / (float) CORRE, 0, 1);
		int ahora = antes == cuantas ? cuantas : Math.round(antes + (cuantas - antes) * (1 - (1 - va) * (1 - va) * (1 - va)));
		dibujar(p, ahora, derecha, suelo, alto, sobre, antes == cuantas ? 0 : (float) Math.sin(va * Math.PI) * alto * .10F, t);
	}

	/** Una cantidad que no es lo que tiene el jugador: no corre desde la última que se vio. */
	static void fijas(Pintor p, int cuantas, float derecha, float suelo, float alto) {
		dibujar(p, cuantas, derecha, suelo, alto, 0, 0, Util.getMillis());
	}

	private static void dibujar(Pintor p, int ahora, float derecha, float suelo, float alto, float sobre, float salta, long t) {
		String n = escrito(ahora);
		float x = derecha - mide(ahora, alto);
		int mh = Math.round(alto * MAS), mw = Math.round(mh * FORMA);
		// Centrada a lo alto con las cifras.
		float mx = x - mw - alto * SEPARA, my = suelo - (alto + mh) / 2;
		p.imagenDe("escena/brillo", mx - alto * .5F, my - alto * .2F, Math.round(mw + alto * 1.6F), Math.round(mh * 1.35F), net.minecraft.util.ARGB.color(Math.round(40 + 70 * sobre), 0xFFFFC94D));
		p.imagenDe("monedas/moneda", mx, my - salta - sobre, mw, mh, 0xFFFFFFFF);
		// Cada pocos segundos, una ola recorre las cifras y salta un destello.
		long fase = t % ENTRE;
		for (int i = 0; i < n.length(); i++) {
			char c = n.charAt(i);
			if (c != ' ') {
				float k = Mth.clamp((fase - i * 70) / 320F, 0, 1);
				float sube = (float) Math.sin(k * Math.PI) * alto * .07F + salta + sobre;
				p.imagenDe("monedas/cifra_" + Character.toLowerCase(c), x, suelo - alto - sube, Math.round(ANCHOS.get(String.valueOf(c)).getAsFloat() * alto), Math.round(alto), 0xFFFFFFFF);
			}
			x += ancho(c, alto);
		}
		destello(p, mx + mw * .78F, my + mh * .2F, alto * .34F, (fase - 100) / (float) OLA);
		destello(p, derecha - alto * .22F, suelo - alto * .80F, alto * .26F, (fase - 430) / (float) OLA);
	}

	/** Una estrella de cuatro puntas que se abre y se cierra. */
	private static void destello(Pintor p, float x, float y, float r, float k) {
		if (k <= 0 || k >= 1) {
			return;
		}
		float s = (float) Math.sin(k * Math.PI) * r;
		int c = 0xFFFFFCE6;
		p.caja(x - s, y - .6F, 2 * s, 1.2F, .6F, c);
		p.caja(x - .6F, y - s, 1.2F, 2 * s, .6F, c);
		p.caja(x - s * .3F, y - s * .3F, s * .6F, s * .6F, s * .3F, c);
	}
}
