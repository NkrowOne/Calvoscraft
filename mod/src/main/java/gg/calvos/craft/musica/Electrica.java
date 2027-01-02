package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Una guitarra eléctrica con su amplificador. Las cuerdas son grabaciones de una de verdad, pulsadas con púa, sin amplificador: dos etapas de válvulas las saturan y una pantalla de doce pulgadas
 * las suaviza. Se puede rasguear o tocar un solo, nota a nota.
 */
public final class Electrica implements Instrumento {
	/** La cuerda de los solos va aparte de las otras seis. */
	private static final int SOLA = 6, POR = 4;
	private static final float VOLUMEN = .105F;

	/** Las notas grabadas, de dos en dos semitonos: una vez se pulsa la de un grupo y la siguiente, la del otro, para que dos seguidas no suenen iguales. */
	private static final int GRAVE = 40, AGUDA = 86, CADA = 4;
	/** Lo que se suma al número de una grabación: la del segundo grupo, la de una nota pisada con el dedo, sin púa, y la de una cuerda apagada con la mano. */
	private static final int OTRAS = 100, PISADAS = 200, APAGADAS = 300;
	/** A partir de qué fuerza vale la grabación fuerte. */
	private static final float FUERTE = .58F;
	/** Lo que se sube una grabación para que el amplificador la reciba como recibe una guitarra, pulsada y apagada, y lo que queda al pisar otra nota sin volver a pulsar. */
	private static final float PULSADA = 6.9F, APAGADA = 2.6F, PISADA = .9F;
	/** En segundos, lo que tarda en quedarse en un tercio la nota de antes al volver a pulsar la cuerda. */
	private static final float CORTA = .0025F;
	/** Cuántos trozos se espera a que se abra una grabación. */
	private static final int PACIENCIA = 90;

	/** Cuánto satura el amplificador con los acordes y con los solos. */
	private static final float LIMPIA = 5, SUCIA = 40;
	/** Cuánto sigue el volumen a cada golpe de la púa, con los acordes y con los solos. */
	private static final float SIGUE = .6F, CANTA = .16F;
	/** El eco de los solos. */
	private static final int ECO = (int) (.37 * HZ);
	/** En los solos, cuántos segundos tiene que durar una nota para que la siguiente se pulse con la púa: en las más seguidas, el dedo la pisa y basta. */
	private static final float PUA = .14F;
	/** Cuánto sube la altura cuando el dedo vibra solo y al sacudirlo del todo, y las veces por segundo. El dedo solo puede estirar la cuerda, y ninguna vuelta le sale igual que la anterior. */
	private static final float VIBRA = .0075F, SACUDE = .024F, VECES = 5.2F, VARIA = .16F;

	private record Gesto(byte que, int n, float fuerza, float dobla, float tarda) {
	}

	/** Una grabación que suena. */
	private static final class Toma {
		final short[] x;
		final float fuerza;
		double i;
		float paso, nivel = 1, cae = 1, abre, y;

		Toma(short[] x, float paso, float fuerza, float abre) {
			this.x = x;
			this.paso = paso;
			this.fuerza = fuerza;
			this.abre = abre;
		}

		void apagar(float tarda) {
			this.cae = Math.min(this.cae, (float) Math.exp(-1 / (tarda * HZ)));
		}

		boolean acabada() {
			return this.nivel < 2e-4F || this.i >= this.x.length - 3;
		}

		float pasa(float vibra) {
			int j = (int) this.i;
			float r = (float) (this.i - j), c = this.x[j + 1], d = this.x[j], e = this.x[j + 2], f = this.x[j + 3];
			float u = (e - d) / 2, v = (f - c) / 2, w = c - e;
			this.y += ((c + r * (u + r * (-3 * w - 2 * u - v + r * (2 * w + u + v)))) / 32768 * this.fuerza * this.nivel - this.y) * this.abre;
			this.i += this.paso * (1 + vibra);
			this.nivel *= this.cae;
			if (this.cae < 1 && this.abre > .05F) {
				// La carne del dedo se lleva antes los agudos.
				this.abre *= .9998F;
			}
			return this.y;
		}
	}

	private final class Cuerda {
		final int cual;
		/** Lo que suena, y lo que sonaba antes de volver a pulsarla: se apaga en un instante. */
		Toma suena, antes;
		/** Cuántas muestras faltan para que la púa la toque. */
		int toca = -1;
		Gesto espera;
		/** Si nadie la pisa, y de qué grupo de grabaciones fue la última. */
		boolean tapada = true, otra;
		/** Cuánto hace que empezó la nota, en segundos; lo que vibra el dedo, y lo que se aparta ahora. */
		float hace, honda, vibra;
		/** Con cuánta fuerza se pulsó. */
		float pulsada = 1;

		Cuerda(int cual) {
			this.cual = cual;
		}

		boolean viva() {
			return this.suena != null || this.antes != null;
		}

		private void pon(int toma, boolean fuerte, float tono, float fuerza, float abre) {
			short[] x = Electrica.this.notas.de(toma, fuerte);
			this.antes = this.suena;
			if (this.antes != null) {
				this.antes.apagar(CORTA);
			}
			this.suena = x == null ? null : new Toma(x, (float) Math.pow(2, tono / 12), fuerza, abre);
			this.hace = 0;
			this.tapada = false;
		}

		void pulsar(Gesto g) {
			// Ningún golpe es igual que el anterior.
			float f = Math.clamp(g.fuerza * (1 + .04F * (float) Electrica.this.azar.nextGaussian()), .05F, 1), nivel = (float) Math.pow(f, 1.4);
			if (g.n < 0) {
				// Sin nota es una cuerda apagada: la mano la roza y solo se oye la púa.
				this.pon(APAGADAS + Math.min(this.cual, 5), true, .3F * (float) Electrica.this.azar.nextGaussian(), nivel * APAGADA, .8F);
				return;
			}
			int toma = toma(g.n, this.otra = !this.otra);
			boolean fuerte = f >= FUERTE;
			this.pulsada = nivel * PULSADA;
			this.pon(toma, fuerte, g.n + g.dobla - toma % OTRAS + .02F * (float) Electrica.this.azar.nextGaussian(), this.pulsada, Math.min(1, .35F + .9F * f));
		}

		/** Otra nota en la misma cuerda sin la púa: el dedo la pisa con fuerza, o se quita de encima. */
		void pisar(int n) {
			int toma = cerca(n, GRAVE + 2);
			if (Electrica.this.notas.de(PISADAS + toma, false) != null) {
				this.pon(PISADAS + toma, false, n - toma, this.pulsada * PISADA, 1);
			} else if (this.suena != null) {
				// Mientras se abre su grabación, sirve la misma, cambiada de altura.
				this.suena.paso *= (float) Math.pow(2, (n - Electrica.this.dedo) / 12.0);
				this.hace = 0;
			}
		}

		/** @param tarda en segundos, lo que tarda en quedarse en un tercio */
		void tapar(float tarda) {
			if (this.suena != null && !this.tapada) {
				this.suena.apagar(tarda);
			}
			this.tapada = true;
		}

		float pasa() {
			if (this.toca >= 0 && this.toca-- == 0) {
				this.pulsar(this.espera);
			}
			float s = 0;
			if (this.antes != null) {
				s += this.antes.pasa(this.vibra);
				this.antes = this.antes.acabada() ? null : this.antes;
			}
			if (this.suena != null) {
				s += this.suena.pasa(this.vibra);
				this.suena = this.suena.acabada() ? null : this.suena;
			}
			return s;
		}
	}

	private static int cerca(int n, int desde) {
		return Math.clamp(desde + CADA * Math.round((n - desde) / (float) CADA), desde, desde + (AGUDA - desde) / CADA * CADA);
	}

	/** La grabación más cercana a esa nota, de uno de los dos grupos. */
	private static int toma(int n, boolean otra) {
		return otra ? OTRAS + cerca(n, GRAVE + 2) : cerca(n, GRAVE);
	}

	/** Las grabaciones que usa, primero las que más. */
	public static List<Integer> tomas(boolean fuertes) {
		List<Integer> l = new ArrayList<>();
		for (int n : new int[]{56, 60, 64, 52, 68, 48, 44, 40, 72, 76, 80, 84}) {
			l.add(n);
			l.add(OTRAS + n + 2);
			if (!fuertes) {
				l.add(PISADAS + n + 2);
			}
		}
		if (fuertes) {
			for (int c = 0; c < 6; c++) {
				l.add(APAGADAS + c);
			}
		}
		return l;
	}

	private final Piano.Notas notas;
	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final Random azar = new Random(5);
	private final Cuerda[] cuerdas = new Cuerda[7];
	/** En los solos, la nota, cuánto sacude el dedo y por dónde va el vibrato. */
	private int dedo = 64, aguarda;
	private float sacude, balanceo, vuelta = 1, cuanto = 1, hondaMeta = 1;
	private volatile boolean callada = true;
	/** Cuánto satura: más en los solos que en los acordes. */
	private float gana = LIMPIA, ganaMeta = LIMPIA, puerta, mide, golpe, tope, aire = 1, empuje = 1, lpEco;
	private final float[] eco = new float[ECO];
	private int iEco, quedaEco;
	/** El pedal: mientras está pisado, los acordes saturan tanto como un solo. */
	private boolean pedal;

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
		Filtro[] f = {new Filtro('a', 78, 1.1, 0, HZ), new Filtro('p', 115, 1.2, 4, HZ), new Filtro('p', 430, 1, -4.5, HZ), new Filtro('p', 2500, 1.3, 5.5, HZ), new Filtro('p', 3700, 2.6, 1.5, HZ), new Filtro('b', 4900, .95, 0, HZ), new Filtro('b', 5400, .75, 0, HZ), new Filtro('p', 1300, 3, -2, HZ)};
		for (int i = 0; i < PANTALLA.length; i++) {
			float x = i == 0 ? 1 : 0;
			for (Filtro q : f) {
				x = q.pasa(x);
			}
			PANTALLA[i] = x * (i > 300 ? (384 - i) / 84F : 1);
		}
	}

	public Electrica(Piano.Notas notas) {
		this.notas = notas;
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

	/** Si aún se está abriendo la grabación que necesita. */
	private boolean falta(Gesto g) {
		boolean cuerda = (g.que & CUERDA) != 0;
		if (!cuerda && g.que != NOTA) {
			return false;
		}
		return this.notas.de(g.n < 0 ? APAGADAS + Math.min(g.que & 7, 5) : toma(g.n, !this.cuerdas[cuerda ? g.que & 7 : SOLA].otra), g.n < 0 || g.fuerza >= FUERTE) == null;
	}

	private void hacer() {
		Gesto g;
		while ((g = this.cola.peek()) != null) {
			if (this.falta(g) && ++this.aguarda < PACIENCIA) {
				return;
			}
			this.aguarda = 0;
			this.cola.poll();
			if ((g.que & CUERDA) != 0) {
				Cuerda c = this.cuerdas[g.que & 7];
				c.espera = g;
				c.toca = Math.round(g.tarda / 1000 * HZ);
				this.ganaMeta = this.pedal ? SUCIA : LIMPIA;
				this.cuerdas[SOLA].tapar(.02F);
			} else if (g.que == NOTA) {
				Cuerda c = this.cuerdas[SOLA];
				if (c.toca >= 0) {
					// La púa ya está en ello.
					c.espera = g;
				} else if (c.tapada || g.n != this.dedo && (c.hace > PUA || c.suena == null)) {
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
			} else if (g.que == PEDAL) {
				this.pedal = g.n > 0;
			} else if (g.que == CALLA) {
				this.pedal = false;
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
				if (c.viva() || c.toca >= 0) {
					if (c.cual == SOLA) {
						// Al mantener una nota, el dedo vibra solo; y si se sacude, más.
						c.hace += 1F / HZ;
						c.honda += (Math.max(VIBRA * Math.clamp((c.hace - .35F) / .7F, 0, 1), SACUDE * this.sacude) - c.honda) * .0006F;
						this.balanceo += (VECES + this.sacude) * this.vuelta / HZ;
						if (this.balanceo >= 1) {
							this.balanceo -= 1;
							this.vuelta = 1 + VARIA * .5F * (float) Math.clamp(this.azar.nextGaussian(), -2, 2);
							this.hondaMeta = 1 + VARIA * (float) Math.clamp(this.azar.nextGaussian(), -2, 2);
						}
						this.cuanto += (this.hondaMeta - this.cuanto) * .0004F;
						c.vibra = c.honda * this.cuanto * (1 - (float) Math.cos(2 * Math.PI * this.balanceo));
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
			algo |= c.toca >= 0 || c.suena != null;
		}
		if (!algo) {
			Arrays.fill(this.eco, 0);
			this.lpEco = this.golpe = this.tope = 0;
			this.callada = true;
		}
	}
}
