package gg.calvos.craft.musica;

import java.util.Random;

/**
 * Un amplificador de guitarra de mucha distorsión y su pantalla. La señal de la pastilla pasa por un pedal que aprieta los graves, tres etapas de válvulas, los tonos y la etapa de potencia,
 * y de ahí a un altavoz de doce pulgadas con un micrófono delante: uno distinto para cada oído, para que no suene plano.
 */
public final class Ampli {
	private static final int HZ = Instrumento.HZ, POR = 4, RITMO = HZ * POR;
	private static final int TAPAS = 48, LARGO = 640;
	private static final float[] CUELA = new float[TAPAS];
	/** Lo que da cada altavoz delante de su micrófono, en decibelios. */
	private static final double[][] RESPUESTA = {
		{40, -24}, {60, -13}, {80, -4}, {100, 1.5}, {125, 2.5}, {160, 1}, {200, 0}, {300, -1}, {400, -1}, {550, -.5}, {750, 1}, {1000, 2}, {1300, 2}, {1600, 3}, {2000, 4}, {2400, 5},
		{2900, 5}, {3400, 5.5}, {4000, 5}, {4600, 3.5}, {5200, .5}, {6000, -5}, {7000, -11}, {8500, -19}, {11000, -29}, {15000, -44}, {22050, -66}};
	private static final float[][] PANTALLAS = {pantalla(11, 1), pantalla(29, .96)};

	static {
		double s = 0;
		for (int i = 0; i < TAPAS; i++) {
			double t = i - (TAPAS - 1) / 2.0, x = 2 * Math.PI * 19000 / RITMO, v = .42 - .5 * Math.cos(2 * Math.PI * (i + .5) / TAPAS) + .08 * Math.cos(4 * Math.PI * (i + .5) / TAPAS);
			CUELA[i] = (float) (Math.sin(x * t) / (Math.PI * t) * v);
			s += CUELA[i];
		}
		for (int i = 0; i < TAPAS; i++) {
			CUELA[i] /= (float) s;
		}
	}

	/** Un filtro de primer orden: lo que pasa por encima o por debajo de un corte. */
	private static final class Uno {
		private final float k;
		private float z;

		Uno(double hz) {
			this.k = (float) (1 - Math.exp(-2 * Math.PI * hz / RITMO));
		}

		float graves(float x) {
			return this.z += (x - this.z) * this.k;
		}

		float agudos(float x) {
			return x - this.graves(x);
		}
	}

	/** Una válvula: por arriba se queda sin sitio enseguida y por abajo aguanta algo más; cuanto más se le pide, más se descentra. */
	private static final class Valvula {
		private final float gana, polo, quieta;
		private final Uno entra, suave;
		private final float carga;
		private float cambia;

		Valvula(double gana, double polo, double desde, double hasta) {
			this.gana = (float) gana;
			this.polo = (float) polo;
			this.entra = new Uno(desde);
			this.suave = new Uno(hasta);
			this.quieta = curva(this.polo);
			this.carga = (float) (1 - Math.exp(-1 / (.012 * RITMO)));
		}

		private static float curva(float v) {
			return v > 0 ? 1 - (float) Math.exp(-v) : ((float) Math.exp(.62F * v) - 1) / .62F;
		}

		float pasa(float x) {
			float v = this.entra.agudos(x) * this.gana;
			// Lo que se pasa por arriba deja cargado el condensador, y la válvula se corre hacia abajo.
			this.cambia += (Math.max(0, v - 1.5F) * .09F - this.cambia) * this.carga;
			return this.suave.graves(curva(v + this.polo - Math.min(this.cambia, 1.2F)) - this.quieta);
		}
	}

	/** Los mandos de graves, medios y agudos, como en los amplificadores de siempre: los tres se afectan entre sí. */
	private static final class Tonos {
		private final double b1, b2, b3, a1, a2, a3;
		private final double[] x = new double[3], y = new double[3];

		Tonos(double t, double m, double l) {
			double r1 = 250e3, r2 = 1e6, r3 = 25e3, r4 = 47e3, c1 = 500e-12, c2 = 20e-9, c3 = 20e-9;
			double sb1 = t * c1 * r1 + m * c3 * r3 + l * (c1 * r2 + c2 * r2) + (c1 * r3 + c2 * r3);
			double sb2 = t * (c1 * c2 * r1 * r4 + c1 * c3 * r1 * r4) - m * m * (c1 * c3 * r3 * r3 + c2 * c3 * r3 * r3) + m * (c1 * c3 * r1 * r3 + c1 * c3 * r3 * r3 + c2 * c3 * r3 * r3)
				+ l * (c1 * c2 * r1 * r2 + c1 * c2 * r2 * r4 + c1 * c3 * r2 * r4) + l * m * (c1 * c3 * r2 * r3 + c2 * c3 * r2 * r3) + (c1 * c2 * r1 * r3 + c1 * c2 * r3 * r4 + c1 * c3 * r3 * r4);
			double sb3 = l * m * (c1 * c2 * c3 * r1 * r2 * r3 + c1 * c2 * c3 * r2 * r3 * r4) - m * m * (c1 * c2 * c3 * r1 * r3 * r3 + c1 * c2 * c3 * r3 * r3 * r4)
				+ m * (c1 * c2 * c3 * r1 * r3 * r3 + c1 * c2 * c3 * r3 * r3 * r4) + t * c1 * c2 * c3 * r1 * r3 * r4 - t * m * c1 * c2 * c3 * r1 * r3 * r4 + t * l * c1 * c2 * c3 * r1 * r2 * r4;
			double sa1 = (c1 * r1 + c1 * r3 + c2 * r3 + c2 * r4 + c3 * r4) + m * c3 * r3 + l * (c1 * r2 + c2 * r2);
			double sa2 = m * (c1 * c3 * r1 * r3 - c2 * c3 * r3 * r4 + c1 * c3 * r3 * r3 + c2 * c3 * r3 * r3) + l * m * (c1 * c3 * r2 * r3 + c2 * c3 * r2 * r3) - m * m * (c1 * c3 * r3 * r3 + c2 * c3 * r3 * r3)
				+ l * (c1 * c2 * r2 * r4 + c1 * c2 * r1 * r2 + c1 * c3 * r2 * r4 + c2 * c3 * r2 * r4) + (c1 * c2 * r1 * r4 + c1 * c3 * r1 * r4 + c1 * c2 * r3 * r4 + c1 * c2 * r1 * r3 + c1 * c3 * r3 * r4 + c2 * c3 * r3 * r4);
			double sa3 = l * m * (c1 * c2 * c3 * r1 * r2 * r3 + c1 * c2 * c3 * r2 * r3 * r4) - m * m * (c1 * c2 * c3 * r1 * r3 * r3 + c1 * c2 * c3 * r3 * r3 * r4)
				+ m * (c1 * c2 * c3 * r3 * r3 * r4 + c1 * c2 * c3 * r1 * r3 * r3 - c1 * c2 * c3 * r1 * r3 * r4) + l * c1 * c2 * c3 * r1 * r2 * r4 + c1 * c2 * c3 * r1 * r3 * r4;
			double c = 2.0 * RITMO, cc = c * c, ccc = cc * c, a0 = -1 - sa1 * c - sa2 * cc - sa3 * ccc;
			this.b1 = (-sb1 * c - sb2 * cc - sb3 * ccc) / a0;
			this.b2 = (-sb1 * c + sb2 * cc + 3 * sb3 * ccc) / a0;
			this.b3 = (sb1 * c + sb2 * cc - 3 * sb3 * ccc) / a0;
			this.b4 = (sb1 * c - sb2 * cc + sb3 * ccc) / a0;
			this.a1 = (-3 - sa1 * c + sa2 * cc + 3 * sa3 * ccc) / a0;
			this.a2 = (-3 + sa1 * c + sa2 * cc - 3 * sa3 * ccc) / a0;
			this.a3 = (-1 + sa1 * c - sa2 * cc + sa3 * ccc) / a0;
		}

		private final double b4;

		float pasa(float e) {
			double s = this.b1 * e + this.b2 * this.x[0] + this.b3 * this.x[1] + this.b4 * this.x[2] - this.a1 * this.y[0] - this.a2 * this.y[1] - this.a3 * this.y[2];
			this.x[2] = this.x[1];
			this.x[1] = this.x[0];
			this.x[0] = e;
			this.y[2] = this.y[1];
			this.y[1] = this.y[0];
			this.y[0] = s;
			return (float) s;
		}
	}

	private final Uno aprieta, pedal, quita;
	private final Valvula una, fria, otra;
	private final Tonos tonos;
	private final Filtro cuerpo, brillo;
	private final Uno limpia = new Uno(25);
	private final float gana, empuja;
	private final float[] sube = new float[TAPAS / POR], baja = new float[TAPAS], caja = new float[LARGO];
	private int iSube, iBaja, iCaja, soplo = 1;
	/** Lo que sale por cada lado. */
	public float izq, der;

	/**
	 * @param gana cuánto distorsiona, de 0 a 1
	 * @param aprieta por debajo de qué frecuencia se quitan los graves antes de distorsionar
	 */
	public Ampli(double gana, double aprieta, double graves, double medios, double agudos) {
		this.gana = (float) gana;
		this.aprieta = new Uno(aprieta);
		this.pedal = new Uno(720);
		this.quita = new Uno(6500);
		this.una = new Valvula(2 + 10 * gana, .15, 80, 11000);
		this.fria = new Valvula(2 + 9 * gana, -.45, 110, 9500);
		this.otra = new Valvula(1.5 + 4.5 * gana, .2, 45, 9000);
		this.tonos = new Tonos(agudos, medios, graves);
		this.cuerpo = new Filtro('p', 105, .9, 4.5, RITMO);
		this.brillo = new Filtro('p', 3800, .7, 4, RITMO);
		this.empuja = (float) (3 + 4 * gana);
	}

	/** Cada altavoz, con sus manías: la misma curva de siempre y, encima, los picos y los huecos de un cono que no vibra entero. */
	private static float[] pantalla(long semilla, double corre) {
		int n = 4096, m = n / 2 + 1;
		double[] db = new double[m];
		Random r = new Random(semilla);
		for (int k = 0; k < m; k++) {
			double f = Math.max(k * (double) HZ / n / corre, 1), y = RESPUESTA[0][1] - 24 * Math.max(0, Math.log(RESPUESTA[0][0] / f) / Math.log(2));
			for (int i = 1; i < RESPUESTA.length; i++) {
				if (f >= RESPUESTA[i - 1][0] && f < RESPUESTA[i][0]) {
					double t = Math.log(f / RESPUESTA[i - 1][0]) / Math.log(RESPUESTA[i][0] / RESPUESTA[i - 1][0]), u = t * t * (3 - 2 * t);
					y = RESPUESTA[i - 1][1] * (1 - u) + RESPUESTA[i][1] * u;
				}
			}
			db[k] = f >= RESPUESTA[RESPUESTA.length - 1][0] ? RESPUESTA[RESPUESTA.length - 1][1] : y;
		}
		for (int i = 0; i < 46; i++) {
			double f = 330 * Math.pow(26, r.nextDouble()), q = 5 + 16 * r.nextDouble(), sube = (r.nextDouble() < .58 ? -1 : .7) * (1 + 3.6 * r.nextDouble()) * Math.min(1, f / 900);
			for (int k = 1; k < m; k++) {
				double d = q * (k * (double) HZ / n / f - f / (k * (double) HZ / n));
				db[k] += sube / (1 + d * d);
			}
		}
		// De la curva al sonido, sin que nada llegue antes de tiempo.
		double[] c = new double[n];
		for (int t = 0; t <= n / 2; t++) {
			double s = 0;
			for (int k = 0; k < m; k++) {
				s += (k == 0 || k == m - 1 ? 1 : 2) * db[k] * Math.log(10) / 20 * Math.cos(2 * Math.PI * k * (double) t / n);
			}
			c[t] = s / n * (t == 0 || t == n / 2 ? 1 : 2);
		}
		double[] re = new double[m], im = new double[m];
		for (int k = 0; k < m; k++) {
			for (int t = 0; t <= n / 2; t++) {
				if (Math.abs(c[t]) > 1e-9) {
					re[k] += c[t] * Math.cos(2 * Math.PI * k * (double) t / n);
					im[k] -= c[t] * Math.sin(2 * Math.PI * k * (double) t / n);
				}
			}
		}
		float[] h = new float[LARGO];
		for (int t = 0; t < LARGO; t++) {
			double s = 0;
			for (int k = 0; k < m; k++) {
				s += (k == 0 || k == m - 1 ? 1 : 2) * Math.exp(re[k]) * Math.cos(im[k] + 2 * Math.PI * k * (double) t / n);
			}
			h[t] = (float) (s / n * (t > LARGO * 3 / 4 ? (LARGO - t) * 4.0 / LARGO : 1));
		}
		return h;
	}

	private float valvulas(float x) {
		x = this.aprieta.agudos(x);
		// El pedal: solo muerde de los medios para arriba.
		float m = this.pedal.agudos(x) * (4 + 14 * this.gana);
		x = this.quita.graves(x * .6F + .55F * m / (float) Math.sqrt(1 + m * m));
		x = this.otra.pasa(this.fria.pasa(this.una.pasa(x)));
		x = this.brillo.pasa(this.cuerpo.pasa(this.tonos.pasa(x))) * this.empuja;
		return this.limpia.agudos(x / (float) Math.cbrt(1 + Math.abs(x * x * x)));
	}

	/** @param x lo que da la pastilla; lo que suena queda en {@link #izq} y {@link #der} */
	public void pasa(float x) {
		// Un soplo que no se oye: sin él, al callar quedarían números tan pequeños que el procesador se atasca.
		this.soplo = this.soplo * 1664525 + 1013904223;
		this.sube[this.iSube] = x + this.soplo * 2e-19F;
		for (int p = 0; p < POR; p++) {
			float s = 0;
			for (int k = 0, j = this.iSube; k < this.sube.length; k++) {
				s += CUELA[k * POR + p] * this.sube[j];
				j = j == 0 ? this.sube.length - 1 : j - 1;
			}
			this.baja[this.iBaja] = this.valvulas(s * POR);
			this.iBaja = this.iBaja + 1 == TAPAS ? 0 : this.iBaja + 1;
		}
		float sale = 0;
		for (int k = 0, j = this.iBaja; k < TAPAS; k++) {
			sale += CUELA[k] * this.baja[j];
			j = j + 1 == TAPAS ? 0 : j + 1;
		}
		this.iSube = this.iSube + 1 == this.sube.length ? 0 : this.iSube + 1;
		this.caja[this.iCaja] = sale;
		float a = 0, b = 0;
		float[] una = PANTALLAS[0], otra = PANTALLAS[1];
		for (int k = 0, j = this.iCaja; k < LARGO; k++) {
			a += una[k] * this.caja[j];
			b += otra[k] * this.caja[j];
			j = j == 0 ? LARGO - 1 : j - 1;
		}
		this.iCaja = this.iCaja + 1 == LARGO ? 0 : this.iCaja + 1;
		this.izq = a;
		this.der = b;
	}
}
