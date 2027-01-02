package gg.calvos.craft.cliente;

import java.util.List;

/**
 * El dibujo de las notas que llegan: cada una, una píldora de su color con el borde de luz, separada de las demás aunque se toquen sin soltar. Se enciende según se acerca y se llena mientras suena.
 * La que se desliza es una cinta como ellas que va de una altura a otra, con un hilo de luz por dentro que dice hacia dónde hay que llevar la mano.
 */
final class Pildoras {
	/** Una nota que llega, en la pantalla. @param y y color, los de donde empieza; @param curva null si no se desliza */
	record Pildora(float x, float w, float y, int color, Curva curva) {
		Pildora(float x, float w, float y, int color) {
			this(x, w, y, color, null);
		}

		float fin() {
			return this.x + this.w;
		}

		float alto(float donde) {
			return this.curva == null ? this.y : this.curva.alto(donde);
		}

		int color(float donde) {
			return this.curva == null ? this.color : this.curva.color(donde);
		}
	}

	/** Por dónde va una que se desliza, en la pantalla. */
	interface Curva {
		float alto(float x);

		int color(float x);

		/** Dónde empieza a subir o a bajar, y dónde acaba. */
		float sale();

		float llega();
	}

	/** En qué puntos se dibuja la punta redonda, y cada cuánto lleva uno lo recto, porque los bordes de la partitura se deshacen poco a poco. En una curva hacen falta más. */
	private static final float[] PUNTA = {0, .03F, .12F, .3F, .6F, 1};
	private static final float CADA = 26, CADA_CURVA = 4;
	/** En cuántos trozos da el borde la vuelta a cada punta, y lo que se aclara. */
	private static final int VUELTA = 10;
	private static final float BORDE = .35F;
	/** Lo que tarda en deshacerse una punta, para que no se mueva a saltos. */
	private static final float SUAVE = .35F;
	/** Lo que se aclara lo tocado, hacia donde va. Y en cuánto recorrido se apaga la que ya ha pasado. */
	private static final float AVANZA = .18F, SE_APAGA = 30;
	/** Las motas que van por dentro de una cinta, y lo que tarda cada una en recorrerla, en milésimas. */
	private static final int MOTAS = 3;
	private static final float RECORRE = 1100;

	private Pildoras() {
	}

	/** Las que llegan: su color y, encima, el borde de luz. Las que ya han pasado se apagan. @param toca el lugar de la que toca ahora, o -1, y junto, lo cerca que está de la luz, de 0 a 1 */
	static void dibuja(Pintor p, List<Pildora> l, int toca, float junto, float linea, float grosor, float izq, float der) {
		for (int i = 0; i < l.size(); i++) {
			Pildora b = l.get(i);
			float pasa = Luces.suave((linea - b.fin()) / SE_APAGA), suyo = i == toca ? junto * (1 - pasa) : 0;
			pinta(p, b, b.x, b.fin(), grosor, 0, 0, .42F + .2F * suyo - .22F * pasa, izq, der);
			borde(p, b, grosor, .6F + .4F * suyo - .35F * pasa, izq, der);
		}
	}

	/** Una línea de luz que le da la vuelta por dentro, hecha como las cintas: así se mueve tan suave como ella. */
	private static void borde(Pintor p, Pildora b, float grosor, float opaca, float izq, float der) {
		float r = Math.min(grosor, b.w) / 2, recto = b.w - 2 * r, fina = r - .5F, alta = grosor / 2 - .5F;
		int tramos = recto < .1F ? 0 : (int) Math.ceil(recto / (b.curva == null ? CADA : CADA_CURVA)), n = 2 * (tramos + VUELTA) + 1;
		float[] x = new float[n], y = new float[n], fino = new float[n];
		int[] tinte = new int[n];
		for (int i = 0; i < n; i++) {
			// Por arriba hacia la derecha, la punta, por abajo hacia la izquierda y la otra punta.
			int j = i % (2 * (tramos + VUELTA)), lado = j / (tramos + VUELTA), k = j % (tramos + VUELTA);
			float va = Math.min(k, tramos) / (float) Math.max(1, tramos), eje = b.x + r + recto * (lado == 0 ? va : 1 - va), cuesta = b.curva == null ? 0 : b.alto(eje + .5F) - b.alto(eje - .5F);
			double giro = Math.PI * (lado - .5 + Math.max(0, k - tramos) / (double) VUELTA) + Math.atan(cuesta);
			x[i] = eje + fina * (float) Math.cos(giro);
			y[i] = b.alto(eje) + alta * (float) Math.sin(giro);
			fino[i] = 1;
			tinte[i] = Luces.opaco(Luces.claro(b.color(eje), BORDE), opaca * Partitura.orilla(x[i], izq, der));
		}
		p.cinta(x, y, fino, tinte, n);
	}

	/** La luz que late alrededor de la que toca ahora. */
	static void respira(Pintor p, Pildora b, float grosor, float cuanto, float izq, float der) {
		int n = 4 + (b.curva == null ? 0 : (int) (b.w / CADA_CURVA));
		float[] x = new float[n], y = new float[n], ancho = new float[n];
		int[] tinte = new int[n];
		for (int i = 0; i < n; i++) {
			boolean punta = i == 0 || i == n - 1;
			x[i] = i == 0 ? b.x - 5 : punta ? b.fin() + 5 : b.x + 3 + (b.w - 6) * (i - 1) / (n - 3);
			y[i] = b.alto(x[i]);
			ancho[i] = grosor * (punta ? 2 : 3.3F);
			tinte[i] = Luces.opaco(b.color(x[i]), punta ? 0 : cuanto * Partitura.orilla(Math.min(x[i], der), izq, der));
		}
		p.luz(x, y, ancho, tinte, n);
	}

	/** Lo que se ha tocado de ellas, entre esos dos puntos. Nunca es más corto que redondo: nada más empezar se enciende la punta entera. */
	static void tocado(Pintor p, List<Pildora> l, float grosor, float desde, float hasta, float izq, float der) {
		for (Pildora b : l) {
			float a = Math.max(desde, b.x), z = Math.min(hasta, b.fin());
			if (z - a > 1) {
				float fin = Math.min(b.fin(), Math.max(z, a + grosor));
				pinta(p, b, Math.max(b.x, Math.min(a, fin - grosor)), fin, grosor, 0, AVANZA, .95F, izq, der);
			}
		}
	}

	/** Lo que llevan dentro las que se deslizan, en lo que aún no ha pasado por la luz: un hilo y unas motas que corren hacia donde acaba. */
	static void hilos(Pintor p, List<Pildora> l, float grosor, float linea, float izq, float der, long ahora) {
		for (Pildora b : l) {
			if (b.curva == null) {
				continue;
			}
			float desde = Math.max(Math.max(linea, izq), b.curva.sale() - grosor), hasta = Math.min(der, b.curva.llega() + grosor), largo = hasta - desde;
			if (largo < CADA_CURVA) {
				continue;
			}
			int n = 2 + (int) (largo / CADA_CURVA);
			float[] x = new float[n], y = new float[n], fino = new float[n], ancho = new float[n];
			int[] hilo = new int[n], halo = new int[n];
			for (int i = 0; i < n; i++) {
				x[i] = desde + largo * i / (n - 1);
				y[i] = b.alto(x[i]);
				float ve = Luces.suave(Math.min(x[i] - desde, hasta - x[i]) / (1.5F * grosor)) * Partitura.orilla(x[i], izq, der);
				fino[i] = grosor * .2F;
				ancho[i] = grosor * 2.6F;
				hilo[i] = Luces.opaco(Luces.BLANCO, .75F * ve);
				halo[i] = Luces.opaco(b.color(x[i]), .34F * ve);
			}
			p.luz(x, y, ancho, halo, n);
			p.cinta(x, y, fino, hilo, n);
			for (int k = 0; k < MOTAS; k++) {
				float va = (ahora / RECORRE + (float) k / MOTAS) % 1, donde = b.curva.sale() + (b.curva.llega() - b.curva.sale()) * va, ve = (float) Math.sin(Math.PI * va), lado = grosor * (.9F + 1.1F * ve);
				if (donde > linea && donde < der) {
					p.imagenDe("escena/brillo", donde - lado, b.alto(donde) - lado, Math.round(2 * lado), Luces.opaco(Luces.BLANCO, .9F * ve * Partitura.orilla(donde, izq, der)));
				}
			}
		}
	}

	/** Un trozo, lejos de los bordes de la partitura. */
	static void pinta(Pintor p, Pildora b, float desde, float hasta, float grosor, float claro, float opaca) {
		pinta(p, b, desde, hasta, grosor, claro, claro, opaca, desde - 999, hasta + 999);
	}

	/** Un trozo, con las puntas redondas. @param claro cuánto se aclara el color donde empieza, y acaba, donde termina */
	private static void pinta(Pintor p, Pildora b, float desde, float hasta, float grosor, float claro, float acaba, float opaca, float izq, float der) {
		float r = Math.min(grosor, hasta - desde) / 2, recto = hasta - desde - 2 * r;
		// Si no hay nada recto, las dos puntas se juntan en un solo punto.
		int tramos = recto < .1F ? 0 : (int) Math.ceil(recto / (b.curva == null ? CADA : CADA_CURVA)), n = 2 * PUNTA.length + tramos - 1;
		float[] x = new float[n], y = new float[n], gordo = new float[n];
		int[] tinte = new int[n];
		for (int i = 0; i < n; i++) {
			int j = n - 1 - i;
			x[i] = i < PUNTA.length ? desde + PUNTA[i] * r : j < PUNTA.length ? hasta - PUNTA[j] * r : desde + r + recto * (i - PUNTA.length + 1) / tramos;
			float punta = Math.max(0, r - Math.min(x[i] - desde, hasta - x[i]));
			y[i] = b.alto(x[i]);
			gordo[i] = grosor * (float) Math.sqrt(Math.max(.02F, 1 - punta * punta / (r * r)));
			float va = (x[i] - desde) / Math.max(1, hasta - desde);
			tinte[i] = Luces.opaco(Luces.claro(b.color(x[i]), claro + (acaba - claro) * va), opaca * Partitura.orilla(x[i], izq, der));
		}
		x[0] -= SUAVE;
		x[n - 1] += SUAVE;
		tinte[0] = Luces.opaco(tinte[0], 0);
		tinte[n - 1] = Luces.opaco(tinte[n - 1], 0);
		p.cinta(x, y, gordo, tinte, n);
	}
}
