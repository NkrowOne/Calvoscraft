package gg.calvos.craft.musica;

import java.util.Arrays;
import java.util.Random;

/**
 * Un instrumento que suena mientras se sopla o se pasa el arco. No dispara grabaciones: vuelve a sumar los armónicos medidos en {@link FichaTimbre},
 * así que la nota, la fuerza y el vibrato cambian en cualquier momento sin cortar el sonido. Lo que hace al enlazar notas está medido en grabaciones de solistas.
 */
public final class Soplo implements Instrumento {
	/** Muestras entre dos cálculos del timbre: 2,5 ms. */
	private static final int PASO = 110;
	private static final float DT = PASO / (float) HZ;
	/** De decibelios a logaritmo natural. */
	private static final float DB = .1151293F;

	/**
	 * En qué se diferencia un instrumento de otro, además de en su timbre.
	 *
	 * @param hoyo cuántos decibelios baja al enlazar dos notas; @param cambia cuánto tarda la altura en cambiar, en segundos
	 * @param presencia cuánto más brillante suena un solista que las notas sueltas de un estudio, en decibelios, y con la fuerza, cuánto más
	 * @param aire cuánto se oye el soplo o el roce del arco, en decibelios
	 * @param tarda cuándo empieza el vibrato de una nota larga, en segundos; @param vibra cuánto; @param cae cuánto se suaviza cada semitono hacia arriba, en decibelios
	 */
	public record Caracter(float hoyo, float cambia, float presencia, float conFuerza, float aire, float tarda, float vibra, float cae) {
		public static final Caracter TROMPETA = new Caracter(12, .013F, 3.2F, 6.5F, 3, .45F, 1, .26F);
		public static final Caracter SAXOFON = new Caracter(6, .009F, 2, 3.5F, 6, .35F, 1, 0);

		public static Caracter de(String clave) {
			return switch (clave) {
				case "saxofon" -> SAXOFON;
				default -> TROMPETA;
			};
		}
	}

	/** Cuánto tiembla la altura, en centésimas de semitono, y cuánto titila cada armónico, en decibelios: ninguna vibración es igual que la anterior. */
	private static final float TEMBLOR = 5, TITILA = .9F;

	private final FichaTimbre ficha;
	private final Caracter caracter;
	private final Random azar;
	private final int k;

	// Las órdenes de quien toca.
	private volatile float nota = 67, fuerza = .6F, dobla;
	private volatile boolean sopla, viaja;

	/** Por dónde va una nota grabada. */
	private final class Lectura {
		private final FichaTimbre.Toma t;
		private final int desde, hasta;
		private float i, sentido = 1, ritmo = 1;
		private boolean saliendo;

		Lectura(FichaTimbre.Toma t, float i) {
			this.t = t;
			this.i = i;
			this.desde = t.inicio();
			this.hasta = t.inicio() + t.cuerpo() - 1;
		}

		/** El final de la misma nota. */
		Lectura salida(float ritmo) {
			Lectura l = new Lectura(this.t, this.hasta + 1);
			l.ritmo = ritmo;
			l.saliendo = true;
			return l;
		}

		void avanza() {
			if (this.saliendo) {
				this.i = Math.min(this.i + DT / FichaTimbre.TRAMA * this.ritmo, this.t.ultima());
			} else if (this.i < this.desde) {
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

		boolean acabada() {
			return this.saliendo && this.i >= this.t.ultima();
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
			return this.lee(this.t.ruido()) - (this.i < 6 && !this.saliendo ? 5 : 0);
		}

		/** Las notas sueltas de un estudio crecen despacio; en una melodía, el golpe va al principio. Lo que hay que corregir, en decibelios. */
		float golpe() {
			if (this.saliendo) {
				return 0;
			}
			int a = (int) this.i, b = Math.min(a + 1, this.t.ultima());
			float[] v = this.t.volumen();
			return -.8F * (this.i < this.desde ? suave((this.i * FichaTimbre.TRAMA - .02F) / .03F) : 1) * (v[a] + (v[b] - v[a]) * (this.i - a));
		}

		private float lee(byte[] v) {
			int a = (int) this.i, b = Math.min(a + 1, v.length - 1);
			return v[a] + (v[b] - v[a]) * (this.i - a);
		}
	}

	/** Una centésima de segundo por debajo de esto no hay ligadura en marcha. */
	private static final float NINGUNA = 9;
	private Lectura actual, anterior, vibra;
	private float mezcla = 1;
	private boolean sonando;
	/** La altura de ahora, y de cuál a cuál va. */
	private float p, pDe, pA;
	/** Los segundos que lleva la nota y la ligadura. */
	private float tNota, tLiga = NINGUNA;
	private float firme = .6F, inclina, nivelNota, ola, tiembla;
	private float desafina, desafinaA, deriva, derivaA;
	private float hondo, resto, previa, centro, ancho;

	// La suma de armónicos: cada uno, con su coseno y su seno, y cuánto cambian en cada muestra.
	private final float[] co, se, dco, dse, db;
	private double fase;
	private float f0 = 392, df0, gRuido, dRuido, n1, n2;
	private int queda;

	public Soplo(FichaTimbre ficha, Caracter caracter, long semilla) {
		this.ficha = ficha;
		this.caracter = caracter;
		this.azar = new Random(semilla);
		this.k = ficha.armonicos;
		this.co = new float[this.k];
		this.se = new float[this.k];
		this.dco = new float[this.k];
		this.dse = new float[this.k];
		this.db = new float[this.k];
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA) {
			this.nota = n;
			this.dobla = dobla;
			this.fuerza = Math.clamp(fuerza, 0, 1);
		}
		this.sopla = que == NOTA;
	}

	/** Avisa de que la mano ya va hacia otra nota: el aire empieza a flojear, como en una ligadura de verdad. */
	public void viaja(boolean v) {
		this.viaja = v;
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

	private int grado(float fuerza) {
		return Math.clamp(Math.round(fuerza * 2 + this.al(.25F)), 0, 2);
	}

	private void empezar(float n) {
		this.tNota = 0;
		this.vibra = new Lectura(this.ficha.vibrada(Math.round(n)), 20 + this.azar.nextInt(40));
		this.desafinaA = 6 * (float) this.azar.nextGaussian();
	}

	private void atacar(float n) {
		this.anterior = this.sonando ? this.actual : null;
		this.mezcla = this.sonando ? 0 : 1;
		this.firme = this.fuerza;
		this.inclina = this.dobla;
		this.actual = new Lectura(this.ficha.lisa(Math.round(n) + this.azar.nextInt(3) - 1, this.grado(this.firme + .06F)), 0);
		this.empezar(n);
		this.p = this.pDe = this.pA = n;
		this.tLiga = NINGUNA;
		this.sonando = true;
		this.nivelNota = this.al(.7F);
		// El primer instante entra algo bajo.
		this.desafina = this.desafinaA - 14;
	}

	private void ligar(float n) {
		float salto = Math.abs(n - this.p);
		this.anterior = this.actual;
		this.mezcla = 0;
		this.actual = new Lectura(this.ficha.lisa(Math.round(n), this.grado(this.firme)), 55 + this.azar.nextInt(30));
		this.empezar(n);
		this.pDe = this.p;
		this.pA = n;
		this.tLiga = 0;
		this.resto = this.hondo;
		this.centro = this.caracter.cambia + salto * .0006F;
		this.ancho = .46F * this.caracter.cambia + salto * .0005F;
		this.nivelNota = this.al(1);
	}

	/** Hacia dónde van la altura y cada armónico en los próximos 2,5 ms. */
	private void calcular() {
		float n = this.nota;
		if (this.sopla) {
			if (!this.sonando || this.actual.saliendo) {
				this.atacar(n);
			} else if (Math.abs(n - this.pA) > .3F) {
				this.ligar(n);
			}
		} else if (this.sonando && !this.actual.saliendo) {
			this.anterior = this.actual;
			this.actual = this.actual.salida(this.tNota < .25F ? 1.5F : 1.1F);
			this.mezcla = 0;
			this.tLiga = NINGUNA;
		}
		if (!this.sonando) {
			Arrays.fill(this.dco, 0);
			Arrays.fill(this.dse, 0);
			return;
		}
		this.tNota += DT;
		this.tLiga += DT;
		this.firme += (this.fuerza - this.firme) * (1 - (float) Math.exp(-DT / .07F));
		this.inclina += (this.dobla - this.inclina) * (1 - (float) Math.exp(-DT / .018F));
		this.desafina += (this.desafinaA - this.desafina) * .035F;
		if (this.azar.nextInt(45) == 0) {
			this.derivaA = this.al(13);
		}
		this.deriva += (this.derivaA - this.deriva) * .022F;
		this.enlazar();
		this.actual.avanza();
		this.vibra.avanza();
		this.espectro();

		Lectura a = this.actual, b = this.anterior;
		float m = this.mezcla, nivel = a.golpe() * m, cents = a.cents() * m, ruido = a.ruido() * m;
		a.suma(this.db, m);
		if (b != null) {
			b.suma(this.db, 1 - m);
			nivel += b.golpe() * (1 - m);
			cents += b.cents() * (1 - m);
			ruido += b.ruido() * (1 - m);
		}
		// El vibrato llega solo en las notas largas y crece poco a poco.
		float v = this.caracter.vibra * suave((this.tNota - this.caracter.tarda) / .7F);
		if (v > 0) {
			this.vibra.suma(this.db, v * .9F);
			cents += this.vibra.cents() * v * 2;
		}
		nivel += this.nivelNota - this.caracter.hoyo * this.hondo - this.caracter.cae * (this.p - 67);

		// El brillo vuelve algo más tarde que el volumen y, a los 80 ms, sobra un poco.
		float t = this.tLiga < NINGUNA ? this.tNota - this.centro : a.saliendo ? NINGUNA : this.tNota - .012F;
		boolean viva = t < NINGUNA;
		float apagado = this.tLiga >= NINGUNA && t < 0 ? 0 : t < 0 ? this.hondo : t < .055F && this.tLiga < NINGUNA ? 1 - t / .055F : 0;
		float brillo = -.375F * this.caracter.hoyo * Math.max(this.hondo, apagado);
		if (viva && t > .02F) {
			brillo += suave((t - .03F) / .05F) * (2 - 4 * suave((t - .09F) / .4F) + 2 * suave((t - .5F) / .6F));
			nivel += suave((t - .02F) / .05F) * (1.2F - 2.6F * suave((t - .09F) / .45F) + 1.4F * suave((t - .55F) / .7F));
		}
		// En las notas largas, el aire nunca es constante.
		this.ola += .0025F * (2.2F + this.al(1));
		float larga = suave((this.tNota - .3F) / .6F);
		nivel += larga * .7F * (float) Math.sin(this.ola);
		brillo += larga * 1.4F * (float) Math.sin(this.ola + .4F);
		this.tiembla += (TEMBLOR * (float) this.azar.nextGaussian() - this.tiembla) * .8F;
		this.repartir(440 * (float) Math.pow(2, (this.p - 69 + (cents + this.desafina + this.deriva + this.tiembla) / 100 + this.inclina) / 12), nivel, brillo, ruido);
		if (a.acabada() && this.mezcla >= 1) {
			this.sonando = false;
		}
	}

	/** Al ligar, el aire flojea unas milésimas mientras los labios cambian de nota. */
	private void enlazar() {
		float hoyo = 0, s = 1;
		if (this.tLiga < .12F) {
			float t = this.tLiga - this.centro;
			s = .9F * suave((t + this.ancho) / (2 * this.ancho)) + (t > 0 ? .1F * (1 - (float) Math.exp(-t / .02F)) : 0);
			hoyo = t < 0 ? suave(this.tLiga / this.centro) : 1 - suave((t - .003F) / .032F);
			this.p = this.pDe + (this.pA - this.pDe) * s;
		} else if (this.tLiga < NINGUNA) {
			this.p = this.pA;
		}
		this.previa += ((this.viaja && this.sopla ? .8F : 0) - this.previa) * (1 - (float) Math.exp(-DT / (this.viaja ? .028F : .012F)));
		this.resto *= .8F;
		this.hondo = Math.max(Math.max(hoyo, this.resto), this.previa);
		if (this.anterior != null) {
			this.mezcla = this.tLiga < NINGUNA ? Math.max(this.mezcla, s) : Math.min(1, this.mezcla + DT / .012F);
			this.anterior.avanza();
			if (this.mezcla >= .999F) {
				this.anterior = null;
				this.mezcla = 1;
			}
		}
	}

	/** El timbre medio de esta altura y esta fuerza, entre las notas grabadas que las rodean. */
	private void espectro() {
		float l = this.firme * 2, alto = Math.clamp(this.p, this.ficha.grave, this.ficha.aguda - .001F);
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
		float energia = 0, presencia = this.caracter.presencia + this.caracter.conFuerza * this.firme;
		for (int j = 0; j < this.k; j++) {
			float h = hz * (j + 1), g = 0, f = 0;
			if (h < 16500) {
				float pre = h < 1600 ? 0 : h < 3200 ? (h - 1600) / 1600 : h < 4200 ? 1 : Math.max(.3F, 1 - (h - 4200) / 6500);
				float mas = (h > 1200 ? brillo * Math.min(1, (h - 1200) / 2200) : 0) + TITILA * Math.min(1, h / 3000) * (float) this.azar.nextGaussian() + pre * presencia;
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
		float aire = Math.max(ruido + 1, -39 + 8 * this.firme + this.caracter.aire);
		this.dRuido = ((float) Math.exp((aire + 10 * Math.log10(energia + 1e-12)) * DB) * 1.25F - this.gRuido) / PASO;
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
