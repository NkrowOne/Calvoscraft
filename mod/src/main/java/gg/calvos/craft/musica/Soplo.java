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

	/** En qué se diferencia un instrumento de otro, además de en su timbre. Lo que no se dice es como en la trompeta. */
	static final class Caracter {
		/** Cuántos decibelios baja al enlazar dos notas, qué parte se adelanta mientras la mano viaja y cuánto tarda la altura en cambiar, en segundos. */
		float hoyo = 5, adelanta = .8F, cambia = .013F;
		/** Cuánto más brillante suena un solista que las notas sueltas de un estudio, en decibelios; con la fuerza, cuánto más; y cuánto se suaviza cada semitono hacia arriba. */
		float presencia = 3.2F, conFuerza = 6.5F, cae = .26F;
		/** Cuánto se oye el soplo o el roce del arco, en decibelios. */
		float aire = 3;
		/** Cuándo empieza el vibrato de una nota larga, en segundos, y cuánto vibra: si hay notas grabadas con vibrato, respecto a ellas; si no, en centésimas de semitono. */
		float tarda = .45F, vibra = 1;
		/** Lo que tarda la altura en seguir a la mano, en segundos: poco con llaves o agujeros, y más con el dedo sobre una cuerda. */
		float resbala = .006F;
		/** Cuánto se ahoga entre una nota y la siguiente, en decibelios, y lo que cae la altura al soltar, en centésimas de semitono. */
		float ahoga = .6F, cede = 14;
		/** Cuánto le tiembla la altura y desde cuánto más abajo ataca, en centésimas de semitono. */
		float temblor = 5, entra = 14;
		/** Lo que tarda en llegar a su volumen, en segundos, y cuánto cambia la fuerza de una nota a otra sin que nadie lo pida. */
		float ataque = .03F, matiz;
		/** Cuánto resuena la caja de madera, en decibelios. */
		float caja;
		/** Lo que se sube o se baja entero, en decibelios, para que ningún instrumento tape a los demás. */
		float gana;

		/** Los que reciben el aire de un fuelle suenan siempre igual de fuerte y no flojean al cambiar de nota. */
		private void fijo(float entra, float ataque) {
			this.hoyo = 1.5F;
			this.adelanta = this.presencia = this.conFuerza = this.cae = this.vibra = 0;
			this.cambia = .005F;
			this.resbala = .003F;
			this.ahoga = 0;
			this.cede = 45;
			this.aire = -40;
			this.temblor = 1;
			this.entra = entra;
			this.ataque = ataque;
		}

		static Caracter de(String clave) {
			Caracter c = new Caracter();
			switch (clave) {
				case "trompeta" -> c.gana = -3;
				case "saxofon" -> {
					c.hoyo = 4;
					c.adelanta = .15F;
					c.cambia = .009F;
					c.presencia = 3;
					c.conFuerza = 4;
					c.cae = 0;
					c.aire = -9;
					c.tarda = .35F;
					c.temblor = 1.8F;
					c.entra = 30;
					c.matiz = .2F;
				}
				case "violin" -> {
					c.hoyo = 2.5F;
					c.adelanta = .5F;
					c.cambia = .009F;
					c.presencia = 1;
					c.conFuerza = 2.5F;
					c.cae = 0;
					c.aire = -5;
					c.tarda = .12F;
					c.vibra = 21;
					c.temblor = 2.5F;
					c.entra = 12;
					c.ataque = .075F;
					c.resbala = .011F;
					c.ahoga = c.cede = 0;
					c.matiz = .12F;
					c.caja = 8;
				}
				case "gaita" -> c.fijo(45, .05F);
				case "roncon" -> c.fijo(70, .22F);
				default -> {
				}
			}
			return c;
		}
	}

	/**
	 * Cuánto refuerza la caja de un violín cada frecuencia, de cuarto en cuarto de semitono desde 100 Hz. Al vibrar, cada armónico sube y baja por sus resonancias:
	 * por eso el vibrato de una cuerda no suena como el de una sirena.
	 */
	private static final float[] CAJA = resonancias(7);

	private static float[] resonancias(long semilla) {
		Random r = new Random(semilla);
		float[] v = new float[370], s = new float[v.length];
		for (int i = 0; i < v.length; i++) {
			v[i] = (float) r.nextGaussian();
		}
		for (int i = 0; i < v.length; i++) {
			float suma = 0, pesos = 0;
			for (int j = -4; j <= 4; j++) {
				float w = (float) Math.exp(-j * j / 4.5F);
				suma += w * v[Math.floorMod(i + j, v.length)];
				pesos += w * w;
			}
			s[i] = suma / (float) Math.sqrt(pesos);
		}
		return s;
	}

	private static float caja(float hz) {
		float x = Math.clamp(48 * (float) (Math.log(hz / 100) / Math.log(2)), 0, CAJA.length - 1.001F);
		int i = (int) x;
		return CAJA[i] + (CAJA[i + 1] - CAJA[i]) * (x - i);
	}

	/** Al soltar: cuánto tarda en empezar a irse y lo deprisa que se va, en segundos. En un cuarto de segundo ya no se oye. */
	private static final float AGUANTA = .04F, SE_VA = .045F;
	/** Cuánto titila cada armónico, en decibelios: ninguna vibración es igual que la anterior. */
	private static final float TITILA = .9F;

	private final FichaTimbre ficha;
	private final Caracter caracter;
	private final Random azar;
	private final int k;

	// Las órdenes de quien toca.
	private volatile float nota = 67, fuerza = .6F, dobla;
	private volatile boolean sopla;
	private volatile float viaja;

	/** Por dónde va una nota grabada. */
	private final class Lectura {
		private final FichaTimbre.Toma t;
		private final int desde, hasta;
		private float i, sentido = 1;

		Lectura(FichaTimbre.Toma t, float i) {
			this.t = t;
			this.i = i;
			this.desde = t.inicio();
			this.hasta = t.inicio() + t.cuerpo() - 1;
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
			return -.8F * (this.i < this.desde ? suave((this.i * FichaTimbre.TRAMA - .02F) / Soplo.this.caracter.ataque) : 1) * (v[a] + (v[b] - v[a]) * (this.i - a));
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
	/** La altura de ahora; la nota en la que está, y la que pide la mano, que llega a saltos y se reparte en el tiempo. */
	private float p, pA, previo, pide, desde, sigue, tarda, tPide;
	/** Los segundos que lleva la nota y la ligadura. */
	private float tNota, tLiga = NINGUNA;
	private float firme = .6F, matiz, nivelNota, nivelA, ola, tiembla, brusca = 1, vibrando;
	private float desafina, desafinaA, deriva, derivaA;
	private float hondo, resto, previa, centro, ancho;
	/** Los segundos que hace que se soltó, y cuántos decibelios se ha ido ya. */
	private float tSuelta, ido;
	private boolean suelta;
	/** El vibrato de una cuerda: por dónde va la vuelta, cuántas da por segundo y lo que abarca. */
	private float balanceo, compas = 6.1F, amplitud = .9F, amplitudA = .9F;

	// La suma de armónicos: cada uno, con su coseno y su seno, y cuánto cambian en cada muestra.
	private final float[] co, se, dco, dse, db;
	private double fase;
	private float f0 = 392, df0, gRuido, dRuido, n1, n2;
	private int queda;

	/** El instrumento de soplo o de arco que se llama así, entero. */
	public static Instrumento de(String clave, long semilla) {
		return clave.equals("gaita") ? new Gaita(semilla) : new Soplo(clave, semilla);
	}

	Soplo(String clave, long semilla) {
		this.ficha = FichaTimbre.de(clave);
		this.caracter = Caracter.de(clave);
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

	@Override
	public void viaja(float cuanto) {
		this.viaja = cuanto;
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
		FichaTimbre.Toma t = this.ficha.vibrada(Math.round(n));
		this.vibra = t == null ? null : new Lectura(t, 20 + this.azar.nextInt(40));
		this.desafinaA = 6 * (float) this.azar.nextGaussian();
	}

	private void atacar(float n) {
		this.anterior = this.sonando ? this.actual : null;
		this.mezcla = this.sonando ? 0 : 1;
		this.brusca = 1;
		this.vibrando = 0;
		this.suelta = false;
		this.matiz = this.caracter.matiz * (.3F + this.al(.6F));
		this.firme = Math.clamp(this.fuerza + this.matiz, 0, 1);
		this.actual = new Lectura(this.ficha.lisa(Math.round(n) + this.azar.nextInt(3) - 1, this.grado(this.firme + .06F)), 0);
		this.empezar(n);
		this.p = this.previo = this.pide = this.desde = this.sigue = n + this.dobla;
		this.pA = n;
		this.tLiga = NINGUNA;
		this.sonando = true;
		this.nivelNota = this.nivelA = this.al(.7F);
		// El primer instante entra algo bajo.
		this.desafina = this.desafinaA - this.caracter.entra;
	}

	private void ligar(float n) {
		float salto = Math.abs(n + this.dobla - this.p);
		// Si la mano va despacio, la altura se desliza y casi no hay cambio que oír.
		this.brusca = Math.clamp(salto / 1.1F, .1F, 1);
		// Como cualquier músico, da más a las notas a las que sube y menos a las de paso.
		this.matiz = this.caracter.matiz * (Math.clamp((n - this.p) / 6, -.7F, 1) + this.al(.5F));
		this.anterior = this.actual;
		this.mezcla = 0;
		this.actual = new Lectura(this.ficha.lisa(Math.round(n), this.grado(this.firme)), 55 + this.azar.nextInt(30));
		this.empezar(n);
		this.pA = n;
		this.tLiga = 0;
		this.resto = this.hondo;
		this.centro = this.caracter.cambia + salto * .0006F;
		this.ancho = .46F * this.caracter.cambia + salto * .0005F;
		this.nivelA = this.al(1);
	}

	/** La altura va donde la mano, sin escalones: lo que ha cambiado desde la última orden se reparte en el tiempo que tardan en llegar. */
	private void seguir() {
		float va = this.nota + this.dobla;
		this.tPide += DT;
		if (va != this.pide) {
			this.desde = this.sigue;
			this.pide = va;
			this.tarda = this.tPide > .06F ? .008F : Math.max(this.tPide, .004F);
			this.tPide = 0;
		}
		this.sigue = this.desde + (this.pide - this.desde) * Math.min(1, (this.tPide + DT) / this.tarda);
		float k = 1 - (float) Math.exp(-DT / this.caracter.resbala);
		this.previo += (this.sigue - this.previo) * k;
		this.p += (this.previo - this.p) * k;
	}

	/** Hacia dónde van la altura y cada armónico en los próximos 2,5 ms. */
	private void calcular() {
		float n = this.nota;
		if (this.sopla) {
			if (!this.sonando || this.suelta) {
				this.atacar(n);
			} else if (Math.abs(n - this.pA) > .3F) {
				this.ligar(n);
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
		this.tLiga += DT;
		this.firme += (Math.clamp(this.fuerza + this.matiz, 0, 1) - this.firme) * (1 - (float) Math.exp(-DT / .07F));
		this.seguir();
		this.nivelNota += (this.nivelA - this.nivelNota) * .12F;
		this.desafina += (this.desafinaA - this.desafina) * .035F;
		if (this.azar.nextInt(45) == 0) {
			this.derivaA = this.al(2.6F * this.caracter.temblor);
		}
		this.deriva += (this.derivaA - this.deriva) * .022F;
		this.enlazar();
		this.actual.avanza();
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
		float v = this.caracter.vibra * suave((this.tNota - this.caracter.tarda) / (this.vibra == null ? .35F : .7F));
		v = this.vibrando += (v - this.vibrando) * (v < this.vibrando ? .14F : 1);
		if (this.vibra != null) {
			this.vibra.avanza();
			if (v > 0) {
				this.vibra.suma(this.db, v * .9F);
				cents += this.vibra.cents() * v * 2;
			}
		} else {
			cents += v * this.dedo();
		}
		nivel += this.nivelNota - this.caracter.hoyo * this.hondo - this.caracter.cae * (this.p - 67);

		// El brillo vuelve algo más tarde que el volumen y, a los 80 ms, sobra un poco.
		float t = this.tLiga < NINGUNA ? this.tNota - this.centro : this.tNota - .012F;
		float apagado = this.tLiga >= NINGUNA && t < 0 ? 0 : t < 0 ? this.hondo : t < .055F && this.tLiga < NINGUNA ? 1 - t / .055F : 0;
		float brillo = -.375F * this.caracter.hoyo * Math.max(this.hondo, apagado);
		if (t > .02F) {
			brillo += this.brusca * suave((t - .03F) / .05F) * (2 - 4 * suave((t - .09F) / .4F) + 2 * suave((t - .5F) / .6F));
			nivel += this.brusca * suave((t - .02F) / .05F) * (1.2F - 2.6F * suave((t - .09F) / .45F) + 1.4F * suave((t - .55F) / .7F));
		}
		// En las notas largas, el aire nunca es constante.
		this.ola += .0025F * (2.2F + this.al(1));
		float larga = suave((this.tNota - .3F) / .6F);
		nivel += larga * .7F * (float) Math.sin(this.ola);
		brillo += larga * 1.4F * (float) Math.sin(this.ola + .4F);
		// Entre dos notas, los labios no acaban de vibrar con ninguna.
		float medio = Math.min(1, Math.abs(this.p - this.nota) / .8F);
		nivel -= .6F * this.caracter.ahoga * medio * medio;
		brillo -= this.caracter.ahoga * medio * medio;
		// Al soltar se apaga con suavidad, antes los agudos, y la altura cae un poco.
		float cae = 0;
		if (this.suelta) {
			this.tSuelta += DT;
			cae = Math.min(1, this.tSuelta / .16F);
			this.ido = 8.686F * ((float) Math.sqrt(this.tSuelta * this.tSuelta + AGUANTA * AGUANTA) - AGUANTA) / SE_VA;
		} else {
			this.ido *= .7F;
		}
		nivel -= this.ido;
		brillo -= 9 * cae;
		cents -= this.caracter.cede * cae * cae;
		this.tiembla += (this.caracter.temblor * (float) this.azar.nextGaussian() - this.tiembla) * .8F;
		this.repartir(440 * (float) Math.pow(2, (this.p - 69 + (cents + this.desafina + this.deriva + this.tiembla) / 100) / 12), nivel + this.caracter.gana, brillo, ruido);
		if (this.suelta && this.ido > 62) {
			this.sonando = false;
		}
	}

	/** El dedo que se balancea sobre la cuerda, de -1,3 a 0,7: baja más de lo que sube, y nunca dos veces igual. */
	private float dedo() {
		if (this.balanceo >= 1) {
			this.balanceo -= 1;
			this.compas = 6.1F + this.al(.45F);
			this.amplitudA = .9F + this.al(.22F);
		}
		this.balanceo += this.compas * DT;
		this.amplitud += (this.amplitudA - this.amplitud) * .03F;
		return this.amplitud * ((float) Math.sin(2 * Math.PI * this.balanceo) - .3F);
	}

	/** Al ligar, el aire flojea unas milésimas mientras los labios cambian de nota. */
	private void enlazar() {
		float hoyo = 0, s = 1;
		if (this.tLiga < .12F) {
			float t = this.tLiga - this.centro;
			s = .9F * suave((t + this.ancho) / (2 * this.ancho)) + (t > 0 ? .1F * (1 - (float) Math.exp(-t / .02F)) : 0);
			hoyo = this.brusca * (t < 0 ? suave(this.tLiga / this.centro) : 1 - suave((t - .003F) / .032F));
		}
		float previa = this.sopla ? this.caracter.adelanta * this.viaja : 0;
		this.previa += (previa - this.previa) * (1 - (float) Math.exp(-DT / (previa > this.previa ? .028F : .012F)));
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
		float l = this.firme * 2, alto = Math.clamp(this.p, this.ficha.grave, Math.max(this.ficha.grave, this.ficha.aguda - .001F));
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
		// Lo que se ha apartado la altura de la nota que se midió.
		float justa = 440 * (float) Math.pow(2, (this.p - 69) / 12);
		float energia = 0, presencia = this.caracter.presencia + this.caracter.conFuerza * this.firme;
		for (int j = 0; j < this.k; j++) {
			float h = hz * (j + 1), g = 0, f = 0;
			if (h < 16500) {
				float pre = h < 1600 ? 0 : h < 3200 ? (h - 1600) / 1600 : h < 4200 ? 1 : Math.max(.3F, 1 - (h - 4200) / 6500);
				float mas = (h > 1200 ? brillo * Math.min(1, (h - 1200) / 2200) : 0) + TITILA * Math.min(1, h / 3000) * (float) this.azar.nextGaussian() + pre * presencia;
				if (this.caracter.caja > 0) {
					mas += this.caracter.caja * (caja(h) - caja(justa * (j + 1)));
				}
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
