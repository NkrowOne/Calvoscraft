package gg.calvos.craft.musica;

import java.util.Arrays;
import java.util.Random;

/**
 * Uno de los dos tubos de una gaita. No dispara grabaciones: vuelve a sumar los armónicos medidos en {@link FichaTimbre}, así que la altura sube y baja sin escalones
 * y sin que el sonido se corte. El aire viene de un fuelle: suena siempre igual de fuerte.
 */
final class Soplo implements Instrumento {
	/** Muestras entre dos cálculos del timbre: 2,5 ms. */
	private static final int PASO = 110;
	private static final float DT = PASO / (float) HZ;
	/** De decibelios a logaritmo natural. */
	private static final float DB = .1151293F;
	/** Al soltar: cuánto tarda en empezar a irse y lo deprisa que se va, en segundos. En un cuarto de segundo ya no se oye. */
	private static final float AGUANTA = .04F, SE_VA = .045F;
	/** Cuánto titila cada armónico, en decibelios: ninguna vibración es igual que la anterior. */
	private static final float TITILA = .9F;
	/** A cuántos semitonos de la nota medida que suena se pasa a otra, lo que lleva quieta la altura y lo que se tarda, en segundos. */
	private static final float LEJOS = 1.3F, QUIETA = .06F, CAMBIA = .15F;

	private final FichaTimbre ficha;
	private final Random azar;
	private final int k;
	/** Desde cuánto más abajo ataca, en centésimas de semitono, y lo que tarda en llegar a su volumen, en segundos. */
	private final float entra, ataque;

	// Las órdenes de quien toca.
	private volatile float pide = 67, fuerza = .5F;
	private volatile boolean sopla;

	/** Por dónde va una nota medida. */
	private final class Lectura {
		private final FichaTimbre.Toma t;
		private final int nota, desde, hasta;
		private float i, sentido = 1;

		Lectura(int nota, float i) {
			this.t = Soplo.this.ficha.lisa(nota, Soplo.this.grado());
			this.nota = nota;
			this.i = i;
			this.desde = this.t.inicio();
			this.hasta = this.t.inicio() + this.t.cuerpo() - 1;
		}

		void avanza() {
			if (this.i < this.desde) {
				this.i += DT / FichaTimbre.TRAMA;
			} else {
				this.i += this.sentido * DT / FichaTimbre.TRAMA / 2;
				// Al llegar a un extremo da la vuelta, y a veces antes, para que no se repita siempre lo mismo.
				if (this.i >= this.hasta) {
					this.i = this.hasta;
					this.sentido = -1;
				} else if (this.sentido < 0 && (this.i <= this.desde + 10 || Soplo.this.azar.nextInt(900) == 0)) {
					this.sentido = 1;
				}
			}
		}

		void suma(float[] db, float peso) {
			int a = (int) this.i, b = Math.min(a + 1, this.t.ultima());
			float r = this.i - a;
			byte[] x = this.t.armonicos()[a], y = this.t.armonicos()[b];
			for (int j = 0; j < db.length; j++) {
				int q = Math.min(j, x.length - 1);
				db[j] += peso * .5F * (x[q] + (y[q] - x[q]) * r);
			}
		}

		float cents() {
			return this.lee(this.t.cents()) * .5F;
		}

		float ruido() {
			return this.lee(this.t.ruido()) - (this.i < 6 ? 5 : 0);
		}

		/** Las notas sueltas de un estudio crecen despacio; en una melodía, el golpe va al principio. Lo que hay que corregir, en decibelios. */
		float golpe() {
			int a = (int) this.i, b = Math.min(a + 1, this.t.ultima());
			float[] v = this.t.volumen();
			return -.8F * (this.i < this.desde ? suave((this.i * FichaTimbre.TRAMA - .02F) / Soplo.this.ataque) : 1) * (v[a] + (v[b] - v[a]) * (this.i - a));
		}

		private float lee(byte[] v) {
			int a = (int) this.i, b = Math.min(a + 1, v.length - 1);
			return v[a] + (v[b] - v[a]) * (this.i - a);
		}
	}

	private Lectura actual, anterior;
	private float mezcla = 1;
	private boolean sonando, suelta;
	/** En una gaita, las notas de una melodía que suena sola no se deslizan: los dedos tapan y destapan agujeros. */
	private final Desliza desliza = new Desliza(.003F, false);
	/** La altura de ahora. */
	private float p;
	/** Los segundos que lleva la nota, los que lleva quieta la altura y los que hace que se soltó. */
	private float tNota, tQuieta, tSuelta;
	private float ola, tiembla, desafina, desafinaA, deriva, derivaA;
	/** Cuántos decibelios se ha ido ya al soltar. */
	private float ido;

	// La suma de armónicos: cada uno, con su coseno y su seno, y cuánto cambian en cada muestra.
	private final float[] co, se, dco, dse, db;
	private double fase;
	private float f0 = 392, df0, gRuido, dRuido, n1, n2;
	private int queda;

	Soplo(String clave, float entra, float ataque, long semilla) {
		this.ficha = FichaTimbre.de(clave);
		this.entra = entra;
		this.ataque = ataque;
		this.azar = new Random(semilla);
		this.k = this.ficha.armonicos;
		this.co = new float[this.k];
		this.se = new float[this.k];
		this.dco = new float[this.k];
		this.dse = new float[this.k];
		this.db = new float[this.k];
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA) {
			this.pide = n + dobla;
			this.fuerza = Math.clamp(fuerza, 0, 1);
		}
		this.sopla = que == NOTA;
	}

	@Override
	public boolean callada() {
		return !this.sonando && !this.sopla;
	}

	private float al(float amplitud) {
		return (this.azar.nextFloat() * 2 - 1) * amplitud;
	}

	private static float suave(float x) {
		x = Math.clamp(x, 0, 1);
		return x * x * (3 - 2 * x);
	}

	/** Con cuánta fuerza se grabó la nota que conviene, de 0 a 2. */
	private int grado() {
		return Math.clamp(Math.round(this.fuerza * 2 + this.al(.25F)), 0, 2);
	}

	private void atacar() {
		this.anterior = this.sonando ? this.actual : null;
		this.mezcla = this.sonando ? 0 : 1;
		this.p = this.pide;
		this.desliza.pon(this.p);
		this.actual = new Lectura(Math.round(this.p) + this.azar.nextInt(3) - 1, 0);
		this.desafinaA = 6 * (float) this.azar.nextGaussian();
		// El primer instante entra algo bajo.
		this.desafina = this.desafinaA - this.entra;
		this.tNota = this.tQuieta = 0;
		this.suelta = false;
		this.sonando = true;
	}

	/** La altura va donde la mano. */
	private void seguir() {
		float antes = this.p;
		this.p = this.desliza.ve(this.pide, DT);
		this.tQuieta = Math.abs(this.p - antes) < 4 * DT ? this.tQuieta + DT : 0;
		if (this.anterior != null) {
			this.mezcla = Math.min(1, this.mezcla + DT / (this.tNota < CAMBIA ? .012F : CAMBIA));
			this.anterior.avanza();
			if (this.mezcla >= 1) {
				this.anterior = null;
			}
		} else if (this.tQuieta > QUIETA && Math.abs(this.p - this.actual.nota) > LEJOS) {
			this.anterior = this.actual;
			this.mezcla = 0;
			this.actual = new Lectura(Math.round(this.p), 55 + this.azar.nextInt(30));
			this.desafinaA = 6 * (float) this.azar.nextGaussian();
		}
	}

	/** Hacia dónde van la altura y cada armónico en los próximos 2,5 ms. */
	private void calcular() {
		if (this.sopla) {
			if (!this.sonando || this.suelta) {
				this.atacar();
			}
		} else if (this.sonando && !this.suelta) {
			this.suelta = true;
			this.tSuelta = 0;
		}
		if (!this.sonando) {
			Arrays.fill(this.dco, 0);
			Arrays.fill(this.dse, 0);
			return;
		}
		this.tNota += DT;
		this.seguir();
		this.desafina += (this.desafinaA - this.desafina) * .035F;
		if (this.azar.nextInt(45) == 0) {
			this.derivaA = this.al(2.6F);
		}
		this.deriva += (this.derivaA - this.deriva) * .022F;
		this.tiembla += ((float) this.azar.nextGaussian() - this.tiembla) * .8F;
		this.actual.avanza();
		this.espectro();

		Lectura a = this.actual, b = this.anterior;
		float m = suave(this.mezcla), nivel = a.golpe() * m, cents = a.cents() * m, ruido = a.ruido() * m;
		a.suma(this.db, m);
		if (b != null) {
			b.suma(this.db, 1 - m);
			nivel += b.golpe() * (1 - m);
			cents += b.cents() * (1 - m);
			ruido += b.ruido() * (1 - m);
		}
		// En las notas largas, el aire nunca es constante.
		this.ola += .0025F * (2.2F + this.al(1));
		float larga = suave((this.tNota - .3F) / .6F), brillo = larga * 1.4F * (float) Math.sin(this.ola + .4F);
		nivel += larga * .7F * (float) Math.sin(this.ola);
		// Al soltar se apaga con suavidad, antes los agudos, y la altura cae.
		if (this.suelta) {
			this.tSuelta += DT;
			float cae = Math.min(1, this.tSuelta / .16F);
			this.ido = 8.686F * ((float) Math.sqrt(this.tSuelta * this.tSuelta + AGUANTA * AGUANTA) - AGUANTA) / SE_VA;
			brillo -= 9 * cae;
			cents -= 45 * cae * cae;
		} else {
			this.ido *= .7F;
		}
		this.repartir(440 * (float) Math.pow(2, (this.p - 69 + (cents + this.desafina + this.deriva + this.tiembla) / 100) / 12), nivel - this.ido, brillo, ruido);
		if (this.suelta && this.ido > 62) {
			this.sonando = false;
		}
	}

	/** El timbre medio de esta altura y esta fuerza, entre las notas medidas que las rodean. */
	private void espectro() {
		float l = this.fuerza * 2, alto = Math.clamp(this.p, this.ficha.grave, Math.max(this.ficha.grave, this.ficha.aguda - .001F));
		int d = Math.min(1, (int) l), m = (int) alto;
		float rd = l - d, rm = alto - m;
		float[] a = this.ficha.lisa(m, d).base(), b = this.ficha.lisa(m + 1, d).base(), c = this.ficha.lisa(m, d + 1).base(), e = this.ficha.lisa(m + 1, d + 1).base();
		for (int j = 0; j < this.k; j++) {
			float x = a[j] + (b[j] - a[j]) * rm, y = c[j] + (e[j] - c[j]) * rm;
			this.db[j] = x + (y - x) * rd;
		}
	}

	/** De los decibelios de cada armónico a lo que hay que sumar. */
	private void repartir(float hz, float nivel, float brillo, float ruido) {
		float energia = 0;
		for (int j = 0; j < this.k; j++) {
			float h = hz * (j + 1), g = 0, f = 0;
			if (h < 16500) {
				float mas = (h > 1200 ? brillo * Math.min(1, (h - 1200) / 2200) : 0) + TITILA * Math.min(1, h / 3000) * (float) this.azar.nextGaussian();
				g = (float) Math.exp((this.db[j] + nivel + mas) * DB);
				float q = Math.min(h / 100, this.ficha.fases.length - 1.001F);
				int i = (int) q;
				f = this.ficha.fases[i] + (this.ficha.fases[i + 1] - this.ficha.fases[i]) * (q - i);
			}
			this.dco[j] = (g * (float) Math.cos(f) - this.co[j]) / PASO;
			this.dse[j] = (-g * (float) Math.sin(f) - this.se[j]) / PASO;
			energia += g * g;
		}
		this.df0 = (hz - this.f0) / PASO;
		this.dRuido = ((float) Math.exp((ruido + 1 + 10 * Math.log10(energia + 1e-12)) * DB) * 1.25F - this.gRuido) / PASO;
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		for (int i = 0; i < cuantas; i++) {
			if (this.queda == 0) {
				boolean antes = this.sonando;
				this.calcular();
				if (antes && !this.sonando) {
					Arrays.fill(this.co, 0);
					Arrays.fill(this.se, 0);
					Arrays.fill(this.dco, 0);
					Arrays.fill(this.dse, 0);
					this.gRuido = this.dRuido = 0;
				}
				this.queda = PASO;
			}
			this.queda--;
			izq[i] = der[i] = this.sonando ? this.muestra() : 0;
		}
	}

	private float muestra() {
		this.f0 += this.df0;
		this.fase += this.f0 / HZ;
		if (this.fase >= 1) {
			this.fase -= 1;
		}
		double w = 2 * Math.PI * this.fase;
		float c1 = (float) Math.cos(w), s1 = (float) Math.sin(w), c = c1, s = s1, y = 0;
		for (int j = 0; j < this.k; j++) {
			this.co[j] += this.dco[j];
			this.se[j] += this.dse[j];
			y += this.co[j] * c + this.se[j] * s;
			float t = c * c1 - s * s1;
			s = s * c1 + c * s1;
			c = t;
		}
		// El aire: un ruido suave que sale con cada vibración.
		this.gRuido += this.dRuido;
		this.n1 += .5F * ((float) this.azar.nextGaussian() - this.n1);
		this.n2 += .25F * (this.n1 - this.n2);
		return y + (this.n1 - this.n2) * (.6F + Math.max(0, c1) * .9F) * this.gRuido;
	}
}
