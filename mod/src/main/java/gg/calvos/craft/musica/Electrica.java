package gg.calvos.craft.musica;

import java.util.Arrays;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Una guitarra eléctrica con su amplificador. Cada cuerda es un bucle de sonido que va perdiendo brillo, como una cuerda de acero que vibra entre dos apoyos;
 * la pastilla la escucha en un punto, dos etapas de válvulas la saturan y una pantalla de doce pulgadas la suaviza. Se puede rasguear o tocar un solo, nota a nota.
 */
public final class Electrica implements Instrumento {
	/** La cuerda de los solos va aparte de las otras seis. */
	private static final int SOLA = 6, LARGO = 2048, POR = 4;
	private static final float VOLUMEN = .105F;

	/** Cuánto satura el amplificador con los acordes y con los solos. */
	private static final float LIMPIA = 5, SUCIA = 40;
	/** Lo que se nota el golpe de la púa: el impulso de la cuerda y cuánto lo sigue el volumen, con los acordes y con los solos. */
	private static final float PICO = 2, SIGUE = .6F, CANTA = .16F;
	/** El eco de los solos. */
	private static final int ECO = (int) (.37 * HZ);
	/** En los solos, cuántos segundos tiene que durar una nota para que la siguiente se pulse con la púa: en las más seguidas, el dedo la pisa y basta. */
	private static final float PUA = .14F;
	/** Cuánto se mueve la altura cuando el dedo vibra solo y al sacudirlo del todo, y las veces por segundo. */
	private static final float VIBRA = .0085F, SACUDE = .026F, VECES = 5.4F;

	private record Gesto(byte que, int n, float fuerza, float dobla, float tarda) {
	}

	private final class Cuerda {
		final float[] v = new float[LARGO];
		final int cual;
		int i;
		/** Lo que tarda una vuelta, en muestras, y a dónde va. */
		float vuelta = 200, meta = 200, lp, queda = 1, gana = 1, brillo = .3F;
		/** Cuántas muestras faltan para que la púa la toque y para que la suelte. */
		int toca = -1, suelta = -1;
		Gesto espera;
		boolean viva, tapada;
		/** Cuánto hace que empezó la nota, en segundos; lo que vibra el dedo, y lo que se aparta ahora. */
		float hace, honda, vibra, pico;

		Cuerda(int cual) {
			this.cual = cual;
		}

		void afina(float tono) {
			this.meta = (float) (HZ / (440 * Math.pow(2, (tono - 69) / 12)));
		}

		/** Lo que pierde en cada vuelta: los agudos, en unos segundos; el resto, mucho más despacio. */
		void pierde(float dura, float agudos) {
			this.gana = (float) Math.exp(-6.9 * this.meta / (dura * HZ));
			this.brillo = Math.clamp(6.9F * this.meta / (agudos * HZ) / .09F, .01F, .6F);
		}

		void pulsar(Gesto g) {
			// Sin nota es una cuerda apagada: la mano la roza y solo se oye la púa.
			boolean muda = g.n < 0;
			this.afina(muda ? Guitarra.AIRE[this.cual] + 7 : g.n + g.dobla);
			this.vuelta = this.meta;
			this.hace = 0;
			this.tapada = false;
			this.viva = true;
			this.pico = 1;
			this.pierde(this.cual == SOLA ? 26 : 14 - this.cual, this.cual == SOLA ? 5 : 3.4F - .25F * this.cual);
			if (muda) {
				this.tapada = false;
				this.tapar(.016F);
			}
			float f = (float) Math.pow(g.fuerza, 1.4) * (1 + .05F * (float) Electrica.this.azar.nextGaussian());
			// La forma que deja la púa: un escalón, con las esquinas más vivas cuanto más fuerte.
			float punto = .13F + .02F * (float) Electrica.this.azar.nextGaussian(), corte = 1 - (float) Math.exp(-2 * Math.PI * (1500 + 6500 * f) / HZ), a = 0, b = 0;
			int n = (int) this.vuelta + 2;
			for (int vez = 0; vez < 2; vez++) {
				for (int k = 0; k < n; k++) {
					float x = (k < punto * n ? 1 - punto : -punto) + .05F * (float) Electrica.this.azar.nextGaussian();
					a += (x - a) * corte;
					b += (a - b) * corte;
					if (vez == 1) {
						int q = this.i - n + k & LARGO - 1;
						this.v[q] = this.v[q] * .12F + b * f;
					}
				}
			}
		}

		/** Otra nota en la misma cuerda sin la púa: el dedo la pisa con fuerza, o se quita de encima. */
		void pisar(int n) {
			this.afina(n);
			this.pierde(26, 5);
			this.hace = 0;
			this.pico = Math.max(this.pico, .45F);
		}

		/** @param tarda en segundos, lo que tarda en quedarse en un tercio */
		void tapar(float tarda) {
			if (this.viva && !this.tapada) {
				this.tapada = true;
				this.gana = Math.min(this.gana, (float) Math.exp(-this.meta / (tarda * HZ)));
				this.brillo = Math.max(this.brillo, .35F);
			}
		}

		private float lee(float d) {
			int j = (int) d;
			float r = d - j;
			int q = this.i - j;
			float a = this.v[q + 1 & LARGO - 1], b = this.v[q & LARGO - 1], c = this.v[q - 1 & LARGO - 1], e = this.v[q - 2 & LARGO - 1];
			float u = (c - a) / 2, w = (e - b) / 2, z = b - c;
			return b + r * (u + r * (-3 * z - 2 * u - w + r * (2 * z + u + w)));
		}

		float pasa() {
			if (this.toca >= 0 && this.toca-- == 0) {
				// La púa la frena un instante antes de soltarla.
				this.gana *= .3F;
				this.suelta = 260;
			}
			if (this.suelta >= 0 && this.suelta-- == 0) {
				this.pulsar(this.espera);
			}
			if (!this.viva) {
				return 0;
			}
			this.vuelta += (this.meta - this.vuelta) * .004F;
			float d = this.vuelta * (1 - this.vibra) - this.brillo / (1 - this.brillo);
			float x = this.lee(d);
			this.lp += (x - this.lp) * (1 - this.brillo);
			float y = this.lp * this.gana;
			this.v[this.i & LARGO - 1] = y;
			// La pastilla, a una distancia del puente.
			float oye = y - this.v[this.i - (int) (this.vuelta * .11F) & LARGO - 1];
			this.i = this.i + 1 & LARGO - 1;
			// Recién pulsada vibra más, y enseguida pierde ese primer impulso.
			this.pico *= .9995F;
			return oye * (1 + PICO * this.pico);
		}
	}

	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final Random azar = new Random(5);
	private final Cuerda[] cuerdas = new Cuerda[7];
	/** En los solos, la nota, cuánto sacude el dedo y por dónde va el vibrato. */
	private int dedo = 64;
	private float sacude, balanceo;
	private volatile boolean callada = true;
	/** Cuánto satura: más en los solos que en los acordes. */
	private float gana = LIMPIA, ganaMeta = LIMPIA, puerta, mide, golpe, tope, aire = 1, empuje = 1, lpEco;
	private final float[] eco = new float[ECO];
	private int iEco, quedaEco;
	private boolean sola;

	// El amplificador.
	private final Filtro pastilla = new Filtro('b', 4200, 1.6, 0, HZ), entra = new Filtro('a', 110, .7, 0, HZ), medios = new Filtro('p', 850, .7, 6, HZ);
	private final Filtro pasa = new Filtro('a', 40, .7, 0, HZ * POR), oscuro = new Filtro('b', 7200, .6, 0, HZ * POR), otra = new Filtro('a', 30, .7, 0, HZ * POR);
	private static final int TAPAS = 48;
	private static final float[] CUELA = new float[TAPAS];
	private static final float[] PANTALLA = new float[384];
	private final float[] sube = new float[TAPAS / POR], baja = new float[TAPAS], caja = new float[PANTALLA.length];
	private int iSube, iBaja, iCaja;

	static {
		double s = 0;
		for (int i = 0; i < TAPAS; i++) {
			double t = i - (TAPAS - 1) / 2.0, x = 2 * Math.PI * 19000 / (HZ * POR), v = .42 - .5 * Math.cos(2 * Math.PI * (i + .5) / TAPAS) + .08 * Math.cos(4 * Math.PI * (i + .5) / TAPAS);
			CUELA[i] = (float) (Math.sin(x * t) / (Math.PI * t) * v);
			s += CUELA[i];
		}
		for (int i = 0; i < TAPAS; i++) {
			CUELA[i] /= (float) s;
		}
		// La pantalla: un cono grande no da ni los muy graves ni los muy agudos, y resalta los de en medio.
		Filtro[] f = {new Filtro('a', 78, 1.1, 0, HZ), new Filtro('p', 115, 1.2, 4, HZ), new Filtro('p', 430, 1, -4.5, HZ), new Filtro('p', 2500, 1.3, 7, HZ), new Filtro('p', 3700, 2.6, 4, HZ), new Filtro('b', 4900, .95, 0, HZ), new Filtro('b', 5400, .75, 0, HZ), new Filtro('p', 1300, 3, -2, HZ)};
		for (int i = 0; i < PANTALLA.length; i++) {
			float x = i == 0 ? 1 : 0;
			for (Filtro q : f) {
				x = q.pasa(x);
			}
			PANTALLA[i] = x * (i > 300 ? (384 - i) / 84F : 1);
		}
	}

	public Electrica() {
		for (int c = 0; c < 7; c++) {
			this.cuerdas[c] = new Cuerda(c);
		}
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.gesto(que, n, fuerza, dobla, 0);
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
		this.callada = false;
		this.cola.add(new Gesto(que, n, fuerza, dobla, tarda));
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	private void hacer() {
		Gesto g;
		while ((g = this.cola.poll()) != null) {
			if ((g.que & CUERDA) != 0) {
				Cuerda c = this.cuerdas[g.que & 7];
				c.espera = g;
				c.toca = Math.round(g.tarda / 1000 * HZ);
				this.ganaMeta = LIMPIA;
				this.cuerdas[SOLA].tapar(.02F);
			} else if (g.que == NOTA) {
				Cuerda c = this.cuerdas[SOLA];
				if (c.toca >= 0 || c.suelta >= 0) {
					// La púa ya está en ello.
					c.espera = g;
				} else if (!c.viva || c.tapada || g.n != this.dedo && c.hace > PUA) {
					c.espera = g;
					c.toca = 0;
					this.ganaMeta = SUCIA;
					for (int k = 0; k < SOLA; k++) {
						this.cuerdas[k].tapar(.02F);
					}
				} else if (g.n != this.dedo) {
					c.pisar(g.n);
				}
				this.dedo = g.n;
			} else if (g.que == PALANCA) {
				this.sacude = Math.clamp(g.fuerza, 0, 1);
			} else if (g.que == CALLA) {
				for (Cuerda c : this.cuerdas) {
					c.tapar(c.cual == SOLA ? .07F : .03F);
				}
			} else if ((g.que & TAPA) != 0) {
				this.cuerdas[g.que & 7].tapar(.03F);
			}
		}
	}

	/** Las válvulas: por un lado aguantan más que por el otro. */
	private static float valvula(float x) {
		x += .18F;
		return x > 3 ? .82F : x < -3 ? -1.18F : x * (27 + x * x) / (27 + 9 * x * x) - .178F;
	}

	private float amplificar(float x) {
		x = this.medios.pasa(this.entra.pasa(this.pastilla.pasa(x)));
		this.sube[this.iSube] = x;
		float sale = 0;
		for (int p = 0; p < POR; p++) {
			float s = 0;
			for (int k = 0, j = this.iSube; k < this.sube.length; k++) {
				s += CUELA[k * POR + p] * this.sube[j];
				j = j == 0 ? this.sube.length - 1 : j - 1;
			}
			s = valvula(s * POR * this.gana * this.empuje);
			s = this.oscuro.pasa(this.pasa.pasa(s));
			s = this.otra.pasa(valvula(s * 2.6F));
			this.baja[this.iBaja] = s;
			this.iBaja = this.iBaja + 1 == TAPAS ? 0 : this.iBaja + 1;
		}
		for (int k = 0, j = this.iBaja; k < TAPAS; k++) {
			sale += CUELA[k] * this.baja[j];
			j = j + 1 == TAPAS ? 0 : j + 1;
		}
		this.iSube = this.iSube + 1 == this.sube.length ? 0 : this.iSube + 1;
		this.caja[this.iCaja] = sale;
		float y = 0;
		for (int k = 0, j = this.iCaja; k < PANTALLA.length; k++) {
			y += PANTALLA[k] * this.caja[j];
			j = j == 0 ? PANTALLA.length - 1 : j - 1;
		}
		this.iCaja = this.iCaja + 1 == PANTALLA.length ? 0 : this.iCaja + 1;
		return y;
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		this.hacer();
		if (this.callada) {
			Arrays.fill(izq, 0, cuantas, 0);
			Arrays.fill(der, 0, cuantas, 0);
			return;
		}
		for (int i = 0; i < cuantas; i++) {
			float x = 0;
			for (Cuerda c : this.cuerdas) {
				if (c.viva || c.toca >= 0 || c.suelta >= 0) {
					if (c.cual == SOLA) {
						// Al mantener una nota, el dedo vibra solo; y si se sacude, más.
						c.hace += 1F / HZ;
						c.honda += (Math.max(VIBRA * Math.clamp((c.hace - .35F) / .7F, 0, 1), SACUDE * this.sacude) - c.honda) * .0006F;
						this.balanceo += (VECES + this.sacude) / HZ;
						this.balanceo -= this.balanceo >= 1 ? 1 : 0;
						c.vibra = c.honda * (float) Math.sin(2 * Math.PI * this.balanceo);
					}
					x += c.pasa();
				}
			}
			this.gana += (this.ganaMeta - this.gana) * .002F;
			this.mide += (Math.abs(x) - this.mide) * (Math.abs(x) > this.mide ? .02F : .0006F);
			// Cuando ya no vibra nada, se cierra: si no, se oiría el soplido.
			this.puerta += ((this.mide > .0016F ? 1 : 0) - this.puerta) * (this.mide > .0016F ? .02F : .0015F);
			// El amplificador respira con las cuerdas: el golpe sale más fuerte que lo que queda sonando.
			float solo = (this.gana - LIMPIA) / (SUCIA - LIMPIA);
			this.golpe += (Math.abs(x) - this.golpe) * (Math.abs(x) > this.golpe ? .006F : .00022F);
			// Se compara con los golpes más fuertes de los últimos segundos: así una melodía suelta se oye casi tanto como los acordes.
			this.tope = Math.max(this.golpe, this.tope * .999991F);
			// Con una o dos cuerdas satura más: así cantan los punteos, y los acordes enteros no se embarullan.
			this.empuje += (Math.clamp((float) Math.pow(3.2 / Math.max(this.tope, .1F), .7 * (1 - solo)), 1, 4) - this.empuje) * .002F;
			float cuanto = (float) Math.pow(Math.clamp(this.golpe / Math.max(this.tope, .02F), .01F, 1), SIGUE + (CANTA - SIGUE) * solo);
			this.aire += (cuanto * (float) Math.pow(Math.clamp(this.tope / (3.2F - 2.6F * solo), .05F, 2), .12) - this.aire) * .01F;
			float y = this.amplificar(x) * VOLUMEN * this.puerta * this.aire * (1 + .25F * solo);
			float eco = this.eco[this.iEco];
			this.lpEco += (y * solo + eco * .32F - this.lpEco) * .35F;
			this.eco[this.iEco] = this.lpEco;
			this.iEco = this.iEco + 1 == ECO ? 0 : this.iEco + 1;
			this.quedaEco = this.puerta * solo > .05F ? 4 * ECO : this.quedaEco - 1;
			y += eco * .2F;
			izq[i] = y;
			der[i] = y;
		}
		boolean algo = !this.cola.isEmpty() || this.puerta > 2e-4F || this.quedaEco > 0;
		for (Cuerda c : this.cuerdas) {
			algo |= c.toca >= 0 || c.suelta >= 0;
		}
		if (!algo) {
			for (Cuerda c : this.cuerdas) {
				c.viva = false;
				Arrays.fill(c.v, 0);
				c.lp = 0;
			}
			Arrays.fill(this.eco, 0);
			this.lpEco = this.golpe = this.tope = 0;
			this.callada = true;
		}
	}
}
