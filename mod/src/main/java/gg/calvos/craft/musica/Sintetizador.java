package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Un teclado electrónico con cuatro sonidos, cada uno hecho como el aparato de verdad: un piano eléctrico de láminas, un solista que canta,
 * un órgano de ruedas con su altavoz giratorio y una orquesta de cuerda de las antiguas.
 * La palanca dobla lo que suena. El pedal lo mantiene; en el órgano, hace girar el altavoz más deprisa.
 */
public final class Sintetizador implements Instrumento {
	public static final int ELECTRICO = 0, SOLISTA = 1, ORGANO = 2, CUERDAS = 3, SONIDOS = 4;
	/** Lo que dobla la palanca del todo, en semitonos. */
	public static final float DOBLA = 2;
	private static final int TROZO = 32, CABEN = 20;
	private static final double VUELTA = 2 * Math.PI;
	/** Para que los cuatro suenen igual de fuertes. */
	private static final float[] NIVEL = {.95F, .54F, .19F, .23F};
	/** A partir de aquí, cuantas más notas a la vez, más bajan todas: un acorde no tapa a una melodía ni se rompe. */
	private static final float UMBRAL = .34F, CEDE = .3F;

	private record Gesto(byte que, int n, float fuerza, float dobla) {
	}

	/** Una nota. */
	private abstract static class Voz {
		final int n;
		/** Si el dedo la ha soltado, y si ya se apaga: con el pedal pisado, no. */
		boolean suelta, apaga;
		boolean fin;

		Voz(int n) {
			this.n = n;
		}

		/** @param hz lo que sube o baja todo, y cada cuánto una muestra */
		abstract void suma(float[] izq, float[] der, int desde, int hasta, double hz);
	}

	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final List<Voz> voces = new ArrayList<>();
	private final Random azar = new Random();
	private int sonido;
	private boolean pedal;
	private float palanca, doblada;
	/** El solista solo da una nota cada vez: las teclas que siguen pulsadas, para volver a ellas. */
	private final List<Integer> pulsadas = new ArrayList<>();
	private final float[] seca = new float[TROZO], otra = new float[TROZO];
	private final Giratorio giratorio = new Giratorio();
	private final Conjunto conjunto = new Conjunto();
	private final Eco eco = new Eco();
	private float tiembla, rastro, lleno;
	private volatile boolean callada = true;

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.callada = false;
		this.cola.add(new Gesto(que, n, fuerza, dobla));
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	private static double hz(double n) {
		return 440 * Math.pow(2, (n - 69) / 12);
	}

	private void hacer(Gesto g) {
		switch (g.que) {
			case NOTA -> this.nota(Math.clamp(g.n, 0, 127), Math.clamp(g.fuerza, .05F, 1));
			case SUELTA -> this.soltar(g.n);
			case PEDAL -> {
				this.pedal = g.n > 0;
				this.giratorio.deprisa = this.pedal;
				if (!this.pedal) {
					this.voces.forEach(v -> v.apaga |= v.suelta);
				}
			}
			case SONIDO -> {
				int cual = Math.clamp(g.n, 0, SONIDOS - 1);
				if (cual != this.sonido) {
					this.soltarTodo();
					this.sonido = cual;
				}
			}
			case PALANCA -> this.palanca = Math.clamp(g.dobla, -1, 1);
			default -> this.soltarTodo();
		}
	}

	private void soltarTodo() {
		this.pulsadas.clear();
		this.voces.forEach(v -> v.suelta = v.apaga = true);
	}

	private void nota(int n, float f) {
		if (this.sonido == SOLISTA) {
			this.pulsadas.remove((Integer) n);
			this.pulsadas.add(n);
			for (Voz v : this.voces) {
				if (v instanceof Solo s && !s.apaga) {
					s.ve(n, f, this.pulsadas.size() > 1);
					return;
				}
			}
			this.voces.add(new Solo(n, f, this.azar));
			return;
		}
		for (Voz v : this.voces) {
			// La misma tecla otra vez: la de antes se apaga debajo.
			if (v.n == n && !(v instanceof Solo)) {
				v.suelta = v.apaga = true;
			}
		}
		if (this.voces.size() >= CABEN) {
			this.voces.removeFirst();
		}
		this.voces.add(switch (this.sonido) {
			case ORGANO -> new Ruedas(n, f, this.azar, this.voces.stream().allMatch(v -> v.suelta));
			case CUERDAS -> new Cuerda(n, f, this.azar);
			default -> new Lamina(n, f, this.azar);
		});
	}

	private void soltar(int n) {
		if (this.pulsadas.remove((Integer) n)) {
			for (Voz v : this.voces) {
				if (v instanceof Solo s && !s.suelta) {
					if (this.pulsadas.isEmpty()) {
						s.suelta = true;
						s.apaga = !this.pedal;
					} else if (s.va != this.pulsadas.getLast()) {
						// Vuelve a la que sigue pulsada.
						s.ve(this.pulsadas.getLast(), s.fuerza, true);
					}
				}
			}
			return;
		}
		for (Voz v : this.voces) {
			if (v.n == n && !v.suelta && !(v instanceof Solo)) {
				v.suelta = true;
				// El pedal del órgano no mantiene nada.
				v.apaga = !this.pedal || v instanceof Ruedas;
			}
		}
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		Gesto g;
		while ((g = this.cola.poll()) != null) {
			this.hacer(g);
		}
		Arrays.fill(izq, 0, cuantas, 0);
		Arrays.fill(der, 0, cuantas, 0);
		for (int desde = 0; desde < cuantas; desde += TROZO) {
			int hasta = Math.min(cuantas, desde + TROZO), c = hasta - desde;
			this.doblada += (this.palanca * DOBLA - this.doblada) * .09F;
			double hz = Math.pow(2, this.doblada / 12) / HZ;
			this.suenan(izq, der, desde, c, hz, Lamina.class, ELECTRICO);
			this.suenan(izq, der, desde, c, hz, Solo.class, SOLISTA);
			this.suenan(izq, der, desde, c, hz, Ruedas.class, ORGANO);
			this.suenan(izq, der, desde, c, hz, Cuerda.class, CUERDAS);
		}
		this.voces.removeIf(v -> v.fin);
		float pico = 0;
		for (int i = 0; i < cuantas; i++) {
			float a = Math.max(Math.abs(izq[i]), Math.abs(der[i]));
			this.lleno += (a - this.lleno) * (a > this.lleno ? .008F : .00007F);
			float k = this.lleno > UMBRAL ? (UMBRAL + (this.lleno - UMBRAL) * CEDE) / this.lleno : 1;
			izq[i] *= k;
			der[i] *= k;
			pico = Math.max(pico, a);
		}
		this.rastro = Math.max(pico, this.rastro * .9F);
		this.callada = this.voces.isEmpty() && this.cola.isEmpty() && this.rastro < 2e-4F;
	}

	/** Las notas de un sonido, juntas, y el aparato por el que pasan. */
	private void suenan(float[] izq, float[] der, int desde, int c, double hz, Class<? extends Voz> cuales, int cual) {
		Arrays.fill(this.seca, 0);
		Arrays.fill(this.otra, 0);
		boolean hay = false;
		for (Voz v : this.voces) {
			if (v.getClass() == cuales) {
				v.suma(this.seca, this.otra, 0, c, hz);
				hay = true;
			}
		}
		float k = NIVEL[cual];
		switch (cual) {
			case ELECTRICO -> {
				if (!hay) {
					return;
				}
				for (int i = 0; i < c; i++) {
					// Su amplificador: satura un poco con los acordes fuertes, y pasa el sonido de un altavoz al otro.
					float x = (float) Math.tanh(this.seca[i] * .62F) * 1.6F;
					this.tiembla = (this.tiembla + 4.7F / HZ) % 1;
					float t = .26F * (float) Math.sin(VUELTA * this.tiembla);
					izq[desde + i] += x * k * (1 - t);
					der[desde + i] += x * k * (1 + t);
				}
			}
			case SOLISTA -> this.eco.pasa(this.seca, izq, der, desde, c, k);
			case ORGANO -> this.giratorio.pasa(this.seca, izq, der, desde, c, k);
			default -> this.conjunto.pasa(this.seca, izq, der, desde, c, k);
		}
	}

	/** Un diente de sierra sin los agudos que no caben. @param f de 0 a 1; @param paso lo que avanza en cada muestra */
	private static float sierra(double f, double paso) {
		float s = (float) (2 * f - 1);
		if (f < paso) {
			double t = f / paso;
			s -= (float) (t + t - t * t - 1);
		} else if (f > 1 - paso) {
			double t = (f - 1) / paso;
			s -= (float) (t * t + t + t + 1);
		}
		return s;
	}

	// ---- El piano eléctrico ----

	/** Un martillo golpea una lámina de metal que vibra delante de una pastilla. Cuanto más se mueve, más se retuerce la onda: de ahí que gruña al tocar fuerte. */
	private static final class Lamina extends Voz {
		/** Los modos de una lámina sujeta por un extremo, y lo que la aparta de la pastilla. */
		private static final double SEGUNDO = 6.267, TERCERO = 17.55;
		private static final float APARTA = .34F, ANCHA = .9F;
		private final double f0;
		private double f1, f2, f3;
		private float a1, a2, a3, golpe, ruido, ruido2, entra;
		private final float baja1, baja2, baja3, mide;
		private final Random azar;

		Lamina(int n, float f, Random azar) {
			super(n);
			this.azar = azar;
			this.f0 = hz(n + azar.nextGaussian() * .012);
			float grave = Math.clamp((72 - n) / 36F, 0, 1);
			this.a1 = (.2F + .8F * f * f) * (.82F + .3F * grave);
			this.a2 = this.f0 * SEGUNDO < 15000 ? (.012F + .05F * f * f) * (1 - .4F * grave) : 0;
			this.a3 = this.f0 * TERCERO < 15000 ? .0035F + .016F * f * f * f : 0;
			this.baja1 = (float) Math.exp(-1 / (HZ * 2.9 * Math.pow(2, (60 - n) / 20.0)));
			this.baja2 = (float) Math.exp(-1 / (HZ * .3 * Math.pow(2, (60 - n) / 26.0)));
			this.baja3 = (float) Math.exp(-1 / (HZ * .05));
			this.golpe = .05F + .2F * f;
			// Una lámina larga se mueve mucho más que una corta: la pastilla lo compensa.
			this.mide = (float) Math.pow(2, (60 - n) / 60.0) * (.7F + .5F * f);
		}

		@Override
		void suma(float[] izq, float[] der, int desde, int hasta, double hz) {
			double p1 = this.f0 * hz, p2 = p1 * SEGUNDO, p3 = p1 * TERCERO;
			float apaga = this.apaga ? (float) Math.exp(-1 / (HZ * .06)) : 1;
			for (int i = desde; i < hasta; i++) {
				double w1 = VUELTA * this.f1, w2 = VUELTA * this.f2, w3 = VUELTA * this.f3;
				float x = this.a1 * (float) Math.sin(w1) + this.a2 * (float) Math.sin(w2) + this.a3 * (float) Math.sin(w3);
				float corre = this.a1 * (float) Math.cos(w1) + this.a2 * (float) (SEGUNDO * Math.cos(w2)) + this.a3 * (float) (TERCERO * Math.cos(w3));
				float d = (x - APARTA) / ANCHA, q = 1 + d * d;
				this.entra += (1 - this.entra) * .03F;
				// El golpe del martillo en la caja.
				this.ruido += .12F * (this.azar.nextFloat() * 2 - 1 - this.ruido);
				this.ruido2 += .05F * (this.ruido - this.ruido2);
				izq[i] += (-2 * d / (ANCHA * q * q) * corre * .74F + (this.ruido - this.ruido2) * this.golpe) * this.entra * this.mide;
				this.golpe *= .9978F;
				this.a1 *= this.baja1 * apaga;
				this.a2 *= this.baja2 * apaga;
				this.a3 *= this.baja3 * apaga;
				this.f1 = (this.f1 + p1) % 1;
				this.f2 = (this.f2 + p2) % 1;
				this.f3 = (this.f3 + p3) % 1;
			}
			this.fin = this.a1 < 3e-4F;
		}
	}

	// ---- El solista ----

	/** Dos dientes de sierra que casi coinciden y una onda cuadrada una octava más abajo, por un filtro que se abre con cada nota. Cada nota empieza en su sitio: para doblarla está la palanca. */
	private static final class Solo extends Voz {
		/** Lo que tarda el tono en llegar, en segundos: lo justo para que no chasquee. */
		private static final float LLEGA = .006F;
		private int va;
		private float fuerza;
		private double altura, fa, fb, fc, fd;
		private float deriva1, deriva2, vol, abre, lleva, vibra, s1, s2, s3, s4;
		private final Random azar;

		Solo(int n, float f, Random azar) {
			super(n);
			this.azar = azar;
			this.va = n;
			this.fuerza = f;
			this.altura = n;
			this.abre = 1;
			this.fa = azar.nextDouble();
			this.fb = azar.nextDouble();
			this.fc = azar.nextDouble();
		}

		void ve(int n, float f, boolean seguida) {
			this.va = n;
			this.fuerza = f;
			this.suelta = false;
			this.abre = Math.max(this.abre, seguida ? .62F : 1);
			this.lleva = Math.min(this.lleva, .12F);
			if (!seguida) {
				this.altura = Math.clamp(this.altura, n - 7, n + 7);
			}
		}

		@Override
		void suma(float[] izq, float[] der, int desde, int hasta, double hz) {
			float dt = (hasta - desde) / (float) HZ;
			this.altura += (this.va - this.altura) * (1 - Math.exp(-dt / LLEGA));
			this.deriva1 += (float) this.azar.nextGaussian() * .0035F - this.deriva1 * .01F;
			this.deriva2 += (float) this.azar.nextGaussian() * .0035F - this.deriva2 * .01F;
			this.lleva += dt;
			this.vibra = (this.vibra + 5.5F * dt) % 1;
			double tono = this.altura + .17 * Math.clamp((this.lleva - .28F) / .5F, 0, 1) * Math.sin(VUELTA * this.vibra), h = hz(tono) * hz;
			double pa = h * Math.pow(2, (.055 + this.deriva1) / 12), pb = h * Math.pow(2, (-.06 + this.deriva2) / 12), pc = h / 2;
			this.abre += (.34F - this.abre) * (1 - (float) Math.exp(-dt / .3F));
			float corte = Math.min(15000, (float) hz(tono) * (1.3F + 9.5F * this.abre * (.3F + .7F * this.fuerza)) + 260);
			float gg = (float) Math.tan(Math.PI * corte / HZ), gira = gg / (1 + gg), uno = 1 / (1 + gg), k = 1.5F + .7F * this.abre, g4 = gira * gira * gira * gira;
			float quiere = this.apaga ? 0 : .5F + .5F * this.fuerza, paso = 1 - (float) Math.exp(-1 / (HZ * (this.apaga ? .07F : .006F)));
			for (int i = desde; i < hasta; i++) {
				this.fa = (this.fa + pa) % 1;
				this.fb = (this.fb + pb) % 1;
				this.fc = (this.fc + pc) % 1;
				this.fd = (this.fc + .5) % 1;
				float x = .5F * sierra(this.fa, pa) + .5F * sierra(this.fb, pb) + .16F * (sierra(this.fc, pc) - sierra(this.fd, pc));
				// El filtro de escalera: cuatro pasos y lo que vuelve al principio.
				float s = uno * (gira * (gira * (gira * this.s1 + this.s2) + this.s3) + this.s4), u = (float) Math.tanh((x * (1 + .35F * k) - k * s) / (1 + k * g4));
				float v = (u - this.s1) * gira, y = v + this.s1;
				this.s1 = y + v;
				v = (y - this.s2) * gira;
				y = v + this.s2;
				this.s2 = y + v;
				v = (y - this.s3) * gira;
				y = v + this.s3;
				this.s3 = y + v;
				v = (y - this.s4) * gira;
				y = v + this.s4;
				this.s4 = y + v;
				this.vol += (quiere - this.vol) * paso;
				izq[i] += y * this.vol;
			}
			this.fin = this.apaga && this.vol < 3e-4F;
		}
	}

	/** Dos ecos, uno a cada lado, que se van apagando. */
	private static final class Eco {
		private static final int A = (int) (.27 * HZ), B = (int) (.405 * HZ);
		private final float[] a = new float[A], b = new float[B];
		private int i, j;
		private float oscuraA, oscuraB;

		void pasa(float[] x, float[] izq, float[] der, int desde, int c, float k) {
			for (int q = 0; q < c; q++) {
				float ya = this.a[this.i], yb = this.b[this.j];
				// Cada vuelta pierde agudos.
				this.oscuraA += .32F * (ya - this.oscuraA);
				this.oscuraB += .32F * (yb - this.oscuraB);
				this.a[this.i] = x[q] * .8F + this.oscuraB * .3F + 1e-12F;
				this.b[this.j] = x[q] * .6F + this.oscuraA * .3F + 1e-12F;
				this.i = (this.i + 1) % A;
				this.j = (this.j + 1) % B;
				izq[desde + q] += (x[q] + .2F * this.oscuraA + .05F * this.oscuraB) * k;
				der[desde + q] += (x[q] + .2F * this.oscuraB + .05F * this.oscuraA) * k;
			}
		}
	}

	// ---- El órgano ----

	/** Cada tecla suma varias ruedas que giran siempre: lo que se oye al pulsar son sus contactos, que no se cierran a la vez. */
	private static final class Ruedas extends Voz {
		/** Cuántas veces la nota da cada rueda, y cuánto se saca su tirador. */
		private static final double[] VECES = {.5, 1.4983, 1, 2, 2.9966, 4, 5.0397, 5.9932, 8};
		private static final float[] TIRADORES = {1, .8F, 1, .5F, .25F, .22F, .06F, .09F, .2F};
		private final double[] fase = new double[9], hz = new double[9];
		private final float[] cuanto = new float[9], espera = new float[9], sube = new float[9];
		private float toque;
		private final float fuerza;

		/** @param primera si no había otra pulsada: entonces suena también el golpe de la tercera rueda */
		Ruedas(int n, float f, Random azar, boolean primera) {
			super(n);
			this.fuerza = .62F + .38F * f;
			for (int k = 0; k < 9; k++) {
				double h = hz(n) * VECES[k];
				// Las ruedas más agudas no existen: la última se repite una octava más abajo.
				while (h > 5900) {
					h /= 2;
				}
				this.hz[k] = h;
				this.fase[k] = azar.nextDouble();
				this.cuanto[k] = TIRADORES[k];
				this.espera[k] = azar.nextFloat() * .0035F;
			}
			this.toque = primera ? .9F : 0;
		}

		@Override
		void suma(float[] izq, float[] der, int desde, int hasta, double hz) {
			float baja = (float) Math.exp(-1 / (HZ * .22)), vivas = 0;
			for (int k = 0; k < 9; k++) {
				double paso = this.hz[k] * hz;
				this.espera[k] -= (hasta - desde) / (float) HZ;
				float quiere = this.apaga ? 0 : this.espera[k] <= 0 ? 1 : 0;
				for (int i = desde; i < hasta; i++) {
					this.sube[k] += (quiere - this.sube[k]) * .022F;
					this.fase[k] = (this.fase[k] + paso) % 1;
					float s = (float) Math.sin(VUELTA * this.fase[k]), q = this.cuanto[k];
					if (k == 4) {
						q += this.toque;
						this.toque *= baja;
					}
					izq[i] += s * q * this.sube[k] * this.fuerza;
				}
				vivas += this.sube[k];
			}
			this.fin = this.apaga && vivas < 1e-3F;
		}
	}

	/** Su altavoz: una bocina para los agudos y un tambor para los graves, que dan vueltas. Al acercarse y alejarse, el sonido sube y baja de tono y de fuerza. */
	private static final class Giratorio {
		private static final int LARGO = 1024;
		private final float[] agudos = new float[LARGO], graves = new float[LARGO];
		private int i;
		private double bocina, tambor = .3;
		private float corre = .8F, corre2 = .7F, separa, separa2;
		private float coroFase;
		private final float[] barrido = new float[256];
		private boolean deprisa;

		private static float lee(float[] x, int i, float atras) {
			float p = (i & LARGO - 1) + LARGO - atras;
			int a = (int) Math.floor(p);
			float q = p - a;
			return x[a & LARGO - 1] * (1 - q) + x[a + 1 & LARGO - 1] * q;
		}

		void pasa(float[] x, float[] izq, float[] der, int desde, int c, float k) {
			// La bocina pesa poco y acelera enseguida; el tambor tarda.
			this.corre += ((this.deprisa ? 6.7F : .82F) - this.corre) * c / (HZ * .55F);
			this.corre2 += ((this.deprisa ? 5.8F : .68F) - this.corre2) * c / (HZ * 1.9F);
			for (int q = 0; q < c; q++) {
				// El coro del propio órgano: una copia que se adelanta y se atrasa.
				this.barrido[this.i & 255] = x[q];
				this.coroFase = (this.coroFase + 6.9F / HZ) % 1;
				float atras = 22 + 17 * (1 - Math.abs(4 * this.coroFase - 2)), pos = (this.i & 255) + 256 - atras;
				int a = (int) Math.floor(pos);
				float r = pos - a, movida = this.barrido[a & 255] * (1 - r) + this.barrido[a + 1 & 255] * r;
				float s = (float) Math.tanh((x[q] * .62F + movida * .5F) * .34F) * 2.6F;
				this.separa += .108F * (s - this.separa);
				this.separa2 += .108F * (this.separa - this.separa2);
				this.graves[this.i & LARGO - 1] = this.separa2;
				this.agudos[this.i & LARGO - 1] = s - this.separa2;
				this.bocina = (this.bocina + this.corre / HZ) % 1;
				this.tambor = (this.tambor + this.corre2 / HZ) % 1;
				for (int lado = 0; lado < 2; lado++) {
					double b = VUELTA * (this.bocina + lado * .3), t = VUELTA * (this.tambor + lado * .3);
					float cb = (float) Math.cos(b), ct = (float) Math.cos(t);
					float y = lee(this.agudos, this.i, 24 - 15 * cb) * (.72F + .34F * cb) + lee(this.graves, this.i, 24 - 7 * ct) * (.86F + .2F * ct);
					(lado == 0 ? izq : der)[desde + q] += y * k;
				}
				this.i++;
			}
		}
	}

	// ---- Las cuerdas ----

	/** Dos dientes de sierra, el de la nota y el de la octava, que entran y salen despacio. */
	private static final class Cuerda extends Voz {
		private final double f0;
		private double fa, fb;
		private float vol;
		private final float fuerza, sube;

		Cuerda(int n, float f, Random azar) {
			super(n);
			this.f0 = hz(n + azar.nextGaussian() * .02);
			this.fa = azar.nextDouble();
			this.fb = azar.nextDouble();
			this.fuerza = .5F + .5F * f;
			this.sube = 1 - (float) Math.exp(-1 / (HZ * (.16 - .11 * f)));
		}

		@Override
		void suma(float[] izq, float[] der, int desde, int hasta, double hz) {
			double pa = this.f0 * hz, pb = 2 * pa;
			float quiere = this.apaga ? 0 : 1, paso = this.apaga ? 1 - (float) Math.exp(-1 / (HZ * .16)) : this.sube;
			for (int i = desde; i < hasta; i++) {
				this.fa = (this.fa + pa) % 1;
				this.fb = (this.fb + pb) % 1;
				this.vol += (quiere - this.vol) * paso;
				izq[i] += (.75F * sierra(this.fa, pa) + .5F * sierra(this.fb, pb)) * this.vol * this.fuerza;
			}
			this.fin = this.apaga && this.vol < 2e-4F;
		}
	}

	/** Lo que convertía una sola nota en una orquesta: tres copias que se mueven, cada una por su lado, despacio y deprisa a la vez. */
	private static final class Conjunto {
		private static final int LARGO = 2048;
		private final float[] x = new float[LARGO];
		private int i;
		private double lento, rapido;
		private float grave, brilla, brilla2;

		void pasa(float[] entra, float[] izq, float[] der, int desde, int c, float k) {
			for (int q = 0; q < c; q++) {
				// Sin los graves que emborronan y con los agudos redondos.
				this.grave += .018F * (entra[q] - this.grave);
				this.brilla += .5F * (entra[q] - this.grave * .8F - this.brilla);
				this.brilla2 += .5F * (this.brilla - this.brilla2);
				this.x[this.i & LARGO - 1] = this.brilla2;
				this.lento = (this.lento + .61 / HZ) % 1;
				this.rapido = (this.rapido + 5.9 / HZ) % 1;
				float a = this.copia(0), b = this.copia(1 / 3.0), d = this.copia(2 / 3.0);
				izq[desde + q] += (a + .55F * b - .18F * d) * k;
				der[desde + q] += (d + .55F * b - .18F * a) * k;
				this.i++;
			}
		}

		private float copia(double lugar) {
			float p = (this.i & LARGO - 1) + LARGO - (float) (330 + 95 * Math.sin(VUELTA * (this.lento + lugar)) + 13 * Math.sin(VUELTA * (this.rapido + lugar)));
			int e = (int) Math.floor(p);
			float r = p - e;
			return this.x[e & LARGO - 1] * (1 - r) + this.x[e + 1 & LARGO - 1] * r;
		}
	}
}
