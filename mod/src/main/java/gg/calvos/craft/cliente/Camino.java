package gg.calvos.craft.cliente;

import java.util.Arrays;
import java.util.List;
import net.minecraft.util.ARGB;

/** El dibujo de unas notas que se tocan sin soltar: una cinta recta en cada una que, entre dos, sube o baja como un tubo doblado. */
final class Camino {
	/** Una nota que llega, en la pantalla. @param une si sigue a la otra sin soltar, a distinta altura */
	record Barra(float x, float w, float y, int color, boolean une) {
		float fin() {
			return this.x + this.w;
		}
	}

	/** En cuántos trozos se dibuja cada codo; lo que puede ocupar una curva hacia cada lado, y cuánto de la nota; cada cuánto lleva un punto lo recto, y lo que tarda en recuperar el grosor tras un codo muy cerrado. */
	private static final int CODO = 6;
	private static final float HUECO = 13, PARTE = .46F, CADA = 26, ENGORDA = 5;
	/** Lo más empinada que puede ir, en radianes: nunca vuelve atrás. */
	private static final float EMPINADA = 1.47F;
	/** En qué puntos se dibuja la punta redonda. */
	private static final float[] PUNTA = {0, .05F, .2F, .5F, 1};

	private final float grosor;
	/** Cada punto: dónde está, lo ancha que es ahí, de qué color y lo que se lleva recorrido. */
	private float[] x = new float[64], y = new float[64], ancho = new float[64], largo = new float[64];
	private int[] color = new int[64];
	private int n;

	private Camino(float grosor) {
		this.grosor = grosor;
	}

	/** Dibuja las notas que llegan, cada grupo en su cinta. */
	static void dibuja(Pintor p, List<Barra> l, float grosor, float izq, float der) {
		for (int i = 0, j; i < l.size(); i = j + 1) {
			j = frase(l, i);
			Camino c = de(l, i, j, grosor);
			c.pinta(p, l.get(i).x - .7F, l.get(j).fin() + .7F, 1.4F, .5F, .4F, izq, der);
			c.pinta(p, l.get(i).x, l.get(j).fin(), 0, 0, .5F, izq, der);
		}
	}

	/** Lo que se ha tocado de ellas, entre esos dos puntos. */
	static void tocado(Pintor p, List<Barra> l, float grosor, float desde, float hasta, float izq, float der) {
		for (int i = 0, j; i < l.size(); i = j + 1) {
			j = frase(l, i);
			float a = Math.max(desde, l.get(i).x), b = Math.min(hasta, l.get(j).fin());
			if (b - a > 2) {
				de(l, i, j, grosor).pinta(p, a, b, 0, .1F, .95F, izq, der);
			}
		}
	}

	/** La última de las que van unidas a esa. */
	private static int frase(List<Barra> l, int i) {
		while (i + 1 < l.size() && l.get(i).une) {
			i++;
		}
		return i;
	}

	private static Camino de(List<Barra> l, int i, int j, float grosor) {
		Camino c = new Camino(grosor);
		c.punto(l.get(i).x - 1, l.get(i).y, grosor, l.get(i).color);
		for (int k = i; k < j; k++) {
			c.curva(l.get(k), l.get(k + 1));
		}
		c.recto(l.get(j).fin() + 1, l.get(j).y, grosor, l.get(j).color);
		return c;
	}

	private void punto(float x, float y, float ancho, int color) {
		if (this.n > 0 && x <= this.x[this.n - 1] + .01F) {
			return;
		}
		if (this.n == this.x.length) {
			this.x = Arrays.copyOf(this.x, 2 * this.n);
			this.y = Arrays.copyOf(this.y, 2 * this.n);
			this.ancho = Arrays.copyOf(this.ancho, 2 * this.n);
			this.largo = Arrays.copyOf(this.largo, 2 * this.n);
			this.color = Arrays.copyOf(this.color, 2 * this.n);
		}
		this.x[this.n] = x;
		this.y[this.n] = y;
		this.ancho[this.n] = ancho;
		this.color[this.n] = color;
		this.largo[this.n] = this.n == 0 ? 0 : this.largo[this.n - 1] + (float) Math.hypot(x - this.x[this.n - 1], y - this.y[this.n - 1]);
		this.n++;
	}

	/** Hasta ahí, a la misma altura. Con puntos por medio, porque los bordes de la partitura se deshacen poco a poco. */
	private void recto(float hasta, float y, float ancho, int color) {
		float desde = this.x[this.n - 1];
		int trozos = Math.max(1, (int) ((hasta - desde) / CADA));
		for (int k = 1; k <= trozos; k++) {
			this.punto(desde + (hasta - desde) * k / trozos, y, k < trozos ? this.grosor : ancho, color);
		}
	}

	/** De una nota a la siguiente: un codo, un tramo recto y otro codo. */
	private void curva(Barra una, Barra otra) {
		float w = 2 * Math.min(HUECO, PARTE * Math.min(una.w, otra.w)), x = (una.fin() + otra.x - w) / 2, alto = Math.abs(otra.y - una.y), hacia = Math.signum(otra.y - una.y), r = .85F * this.grosor, giro;
		// El codo más abierto que cabe.
		while (true) {
			float queda = w * w + alto * alto - 4 * r * alto;
			giro = queda < 0 ? 9 : (float) (Math.atan2(alto - 2 * r, w) + Math.atan2(2 * r, Math.sqrt(queda)));
			if (giro < EMPINADA || r < .5F) {
				break;
			}
			r *= .85F;
		}
		// Si es muy cerrado, la cinta se estrecha un poco: si no, se pisaría por dentro.
		float ancho = Math.min(this.grosor, 2 * r), aparte = ancho < this.grosor ? ENGORDA : 0;
		if (aparte > 0) {
			this.recto(x - aparte, una.y, this.grosor, una.color);
		}
		this.recto(x, una.y, ancho, una.color);
		for (int k = 1; k <= 2 * CODO; k++) {
			boolean sale = k <= CODO;
			float a = giro * (sale ? k : 2 * CODO + 1 - k) / CODO, dx = r * (float) Math.sin(a), dy = r * (1 - (float) Math.cos(a));
			if (!sale || giro < 9) {
				this.punto(sale ? x + dx : x + w - dx, sale ? una.y + hacia * dy : otra.y - hacia * dy, ancho, ARGB.srgbLerp(Math.clamp(sale ? dy / alto : 1 - dy / alto, 0, 1), una.color, otra.color));
			}
		}
		this.punto(x + w, otra.y, ancho, otra.color);
		if (aparte > 0) {
			this.punto(x + w + aparte, otra.y, this.grosor, otra.color);
		}
	}

	/** Lo que se lleva recorrido al llegar a ese punto. */
	private float hasta(float cx) {
		int k = 1;
		while (k < this.n - 1 && this.x[k] < cx) {
			k++;
		}
		return this.largo[k - 1] + (this.largo[k] - this.largo[k - 1]) * Math.clamp((cx - this.x[k - 1]) / (this.x[k] - this.x[k - 1]), 0, 1);
	}

	/** Un trozo, con las puntas redondas. @param mas lo que se le añade de grosor; @param claro cuánto se aclara el color */
	private void pinta(Pintor p, float desde, float hasta, float mas, float claro, float opaca, float izq, float der) {
		float a = this.hasta(desde), b = this.hasta(hasta), r = Math.min(this.grosor + mas, b - a) / 2;
		float[] cortes = new float[this.n + 2 * PUNTA.length];
		int cuantos = 0, k = 1, van = 0;
		for (float q : PUNTA) {
			cortes[cuantos++] = a + q * r;
			cortes[cuantos++] = b - q * r;
		}
		for (int i = 0; i < this.n; i++) {
			if (this.largo[i] > a && this.largo[i] < b) {
				cortes[cuantos++] = this.largo[i];
			}
		}
		Arrays.sort(cortes, 0, cuantos);
		float[] px = new float[cuantos], py = new float[cuantos], gordo = new float[cuantos];
		int[] tinte = new int[cuantos];
		float antes = -1;
		for (int i = 0; i < cuantos; i++) {
			float s = cortes[i];
			if (i > 0 && s - antes < .05F) {
				continue;
			}
			antes = s;
			while (k < this.n - 1 && this.largo[k] < s) {
				k++;
			}
			float va = Math.clamp((s - this.largo[k - 1]) / (this.largo[k] - this.largo[k - 1]), 0, 1), punta = Math.max(0, r - Math.min(s - a, b - s));
			px[van] = this.x[k - 1] + (this.x[k] - this.x[k - 1]) * va;
			py[van] = this.y[k - 1] + (this.y[k] - this.y[k - 1]) * va;
			gordo[van] = (this.ancho[k - 1] + (this.ancho[k] - this.ancho[k - 1]) * va + mas) * (float) Math.sqrt(Math.max(.02F, 1 - punta * punta / (r * r)));
			tinte[van] = Luces.opaco(Luces.claro(ARGB.srgbLerp(va, this.color[k - 1], this.color[k]), claro), opaca * Partitura.orilla(px[van], izq, der));
			van++;
		}
		p.cinta(px, py, gordo, tinte, van);
	}
}
