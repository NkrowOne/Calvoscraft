package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.IntStream;

/** La percusión grabada golpe a golpe: cada uno se elige por su fuerza, y nunca es el mismo dos veces seguidas. El triángulo y el silbato se calculan aparte. */
public final class Percusion implements Instrumento {
	/** Los golpes: el que se da hacia abajo, el que se da hacia arriba y el de los dos a la vez. Y lo que dura mientras se mantiene: un redoble y un roce. */
	public static final int ABAJO = 0, ARRIBA = 1, AMBOS = 2, REDOBLE = 3, ROCE = 4;
	/** Los golpes que pueden sonar a la vez. */
	private static final int CABEN = 26;
	private static final int PACIENCIA = 90;
	/** A partir de qué volumen se contiene, y cuánto. */
	private static final float CONTIENE = .62F, CUANTO = .35F;

	/**
	 * Una manera de golpear.
	 *
	 * @param tomas sus grabaciones; las dos últimas cifras son la fuerza con la que se dio cada golpe, de 0 a 99
	 * @param tono cuánto se aceleran; lado, de -1, a la izquierda, a 1; gana, en decibelios
	 */
	private record Golpe(int[] tomas, float tono, float lado, float gana) {
	}

	/**
	 * @param golpes en el orden de arriba; null, si no se puede
	 * @param volumen de todos ellos
	 * @param margen los decibelios que hay entre el golpe más flojo y el más fuerte
	 * @param oscuro hasta qué hercios llegan los golpes más flojos: los fuertes brillan más
	 * @param corta lo que tarda en irse el golpe anterior de esa mano al llegar otro y, calla, al soltar: en segundos, hasta un tercio
	 */
	private record Ficha(Golpe[] golpes, float volumen, float margen, float oscuro, float corta, float calla) {
	}

	private static final int[] PARCHE = {19, 21, 33, 40, 58, 60, 62, 73, 77, 83, 91, 98, 99}, ARO = {167, 191, 198, 199};
	private static final int[] CHAS = {40, 43, 44, 45, 47, 50, 51, 53, 55, 58, 59, 60, 65, 66, 67, 69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79};
	private static final int[] PALMA = {51, 56, 60, 63, 64, 65, 66, 67, 68, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82, 86, 89, 90, 92}, SONAJAS = {100}, ARENA = {200};
	private static final int[] CONCHAS = IntStream.rangeClosed(69, 86).filter(n -> n != 70).toArray();
	private static final int[] BADAJO = {48, 50, 52, 56, 64, 65, 66, 75, 76, 77, 78, 79, 80, 81, 82, 84, 87, 88, 90, 93, 94, 99};
	private static final Map<String, Ficha> FICHAS = Map.of(
		"tambor", new Ficha(new Golpe[]{new Golpe(PARCHE, .94F, .12F, 0), new Golpe(PARCHE, .925F, -.12F, -.6F), new Golpe(ARO, .94F, 0, 1), new Golpe(PARCHE, .94F, 0, -1)}, 1.25F, 27, 0, .09F, .2F),
		"maracas", new Ficha(new Golpe[]{new Golpe(CHAS, 1, .35F, 0), new Golpe(CHAS, .91F, -.35F, -.5F), null, null, new Golpe(ARENA, 1, 0, -3)}, 1.05F, 25, 5200, .03F, .05F),
		"pandereta", new Ficha(new Golpe[]{new Golpe(SONAJAS, 1, .1F, -2), new Golpe(SONAJAS, .985F, -.1F, -3), new Golpe(PALMA, 1, 0, 2), new Golpe(SONAJAS, 1.01F, 0, -5)}, .8F, 24, 6500, .045F, .07F),
		"castanuelas", new Ficha(new Golpe[]{new Golpe(CONCHAS, .8F, -.4F, 1), new Golpe(CONCHAS, 1, .4F, 0), null, new Golpe(CONCHAS, 1, .3F, -1)}, .74F, 24, 3400, .02F, .05F),
		"cencerro", new Ficha(new Golpe[]{new Golpe(BADAJO, .8F, .12F, 0), new Golpe(BADAJO, .796F, -.12F, -.8F)}, .85F, 25, 3000, .16F, .13F)
	);
	/** Las sacudidas de unas sonajas: lo que tardan en sonar del todo y en irse, en segundos, y las que siguen temblando después, cuántas y cuánto. */
	private static final float ENTRA = .005F, SACUDE = .032F, TIEMBLA = .1F, SIGUEN = .16F;
	/** El redoble del tambor: cada cuánto cambia de mano y cuándo rebota el palillo, en segundos. */
	private static final float MANO = .104F;
	private static final float[] REBOTES = {0, .026F, .0505F, .0735F, .095F, .1155F, .135F};
	/** Los dedos de la castañuela aguda, uno tras otro, y la grave, que cierra. */
	private static final float DEDO = .062F;

	private record Gesto(byte que, int n, float fuerza, float tarda) {
	}

	/** Un golpe que suena. */
	private static final class Toque {
		final short[] x;
		final int mano;
		final float izq, der, abre;
		double i, paso;
		float nivel, cae = 1, y, entra = 1, sube, seVa = SACUDE;
		/** Cuántas muestras faltan para que empiece y, si es solo un trozo de una grabación más larga, para que se vaya. */
		int espera, dura = Integer.MAX_VALUE;

		Toque(short[] x, int mano, double paso, float nivel, float lado, float abre, int espera) {
			this.x = x;
			this.mano = mano;
			this.paso = paso;
			this.nivel = nivel;
			this.abre = abre;
			this.espera = espera;
			this.izq = (float) Math.sqrt(1 - lado);
			this.der = (float) Math.sqrt(1 + lado);
		}

		void apagar(float tarda) {
			this.cae = Math.min(this.cae, (float) Math.exp(-1 / (tarda * HZ)));
		}

		/** @return si sigue sonando */
		boolean suma(float[] a, float[] b, int cuantas) {
			int k = Math.min(this.espera, cuantas), hay = this.x.length - 3;
			this.espera -= k;
			for (; k < cuantas; k++) {
				int j = (int) this.i;
				if (j >= hay) {
					return false;
				}
				if (this.dura-- == 0) {
					this.apagar(this.seVa);
				}
				float r = (float) (this.i - j), c = this.x[j + 1], d = this.x[j], e = this.x[j + 2], f = this.x[j + 3];
				float u = (e - d) / 2, v = (f - c) / 2, w = c - e, s = (c + r * (u + r * (-3 * w - 2 * u - v + r * (2 * w + u + v)))) / 32768;
				this.y += (s * this.nivel * this.entra - this.y) * this.abre;
				a[k] += this.y * this.izq;
				b[k] += this.y * this.der;
				this.i += this.paso;
				this.nivel *= this.cae;
				this.entra = Math.min(1, this.entra + this.sube);
			}
			return this.nivel > 1e-4F;
		}
	}

	private final String clave;
	private final Ficha ficha;
	private final Piano.Notas notas;
	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final List<Toque> suenan = new ArrayList<>();
	private final Random azar = new Random();
	/** Lo que se oye cada grabación si no se toca su volumen. */
	private final float[] medida = new float[300];
	private int espera, ultima = -1, penultima = -1;
	/** Lo fuerte que van el redoble y el roce, o 0; cuántas muestras faltan para lo siguiente, y a qué mano le toca. */
	private float redoble, roce;
	private int falta, faltaRoce, turno;
	private float pico;
	private volatile boolean callada = true;

	public Percusion(String clave, Piano.Notas notas) {
		this.clave = clave;
		this.ficha = FICHAS.get(clave);
		this.notas = notas;
	}

	/** Si se toca con golpes grabados. */
	public static boolean es(String clave) {
		return FICHAS.containsKey(clave);
	}

	/** Las grabaciones que usa. */
	public static List<Integer> tomas(String clave) {
		return Arrays.stream(FICHAS.get(clave).golpes).filter(g -> g != null).flatMap(g -> Arrays.stream(g.tomas).boxed()).distinct().toList();
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.gesto(que, n, fuerza, dobla, 0);
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
		this.callada = false;
		this.cola.add(new Gesto(que, n, fuerza, tarda));
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	/** Una de las que se dieron con una fuerza parecida, y que no acabe de sonar. @return -1, si aún no hay ninguna abierta */
	private int elige(int[] tomas, float fuerza) {
		int mejor = -1;
		float cerca = 1e9F;
		for (int n : tomas) {
			float lejos = Math.abs(n % 100 - 99 * fuerza) + 14 * this.azar.nextFloat() + (n == this.ultima ? 60 : n == this.penultima ? 25 : 0);
			if (lejos < cerca && this.notas.de(n, false) != null) {
				cerca = lejos;
				mejor = n;
			}
		}
		return mejor;
	}

	/** Lo que se oye: la media de sus primeras cincuenta milésimas o, si es un sonido largo, de todo. */
	private float medida(int n, short[] x, boolean larga) {
		if (this.medida[n] == 0) {
			double s = 0;
			int hasta = larga ? x.length : Math.min(x.length, HZ / 20);
			for (int i = 0; i < hasta; i++) {
				s += (double) x[i] * x[i];
			}
			this.medida[n] = (float) Math.max(1e-3, Math.sqrt(s / hasta) / 32768);
		}
		return this.medida[n];
	}

	/** @param tarda en segundos @return si hay que esperar a que se abran las grabaciones */
	private boolean dar(int cual, float fuerza, float tarda) {
		Golpe g = cual < this.ficha.golpes.length ? this.ficha.golpes[cual] : null;
		if (g == null) {
			return false;
		}
		float f = Math.clamp(fuerza * (1 + .04F * (float) this.azar.nextGaussian()), .02F, 1);
		int n = this.elige(g.tomas, f);
		if (n < 0) {
			return true;
		}
		this.penultima = this.ultima;
		this.ultima = n;
		short[] x = this.notas.de(n, false);
		boolean trozo = g.tomas.length == 1;
		float nivel = this.ficha.volumen * .2F / this.medida(n, x, trozo) * (float) Math.pow(10, (g.gana - this.ficha.margen * (1 - f)) / 20);
		float hz = this.ficha.oscuro == 0 ? 20000 : this.ficha.oscuro * (float) Math.pow(2, 3.4 * f);
		Toque t = new Toque(x, cual, g.tono * (1 + .011 * this.azar.nextGaussian()), nivel, g.lado, 1 - (float) Math.exp(-2 * Math.PI * Math.min(hz, 20000) / HZ), Math.round(tarda * HZ));
		if (trozo) {
			// De una grabación larga, un trozo cualquiera: entra deprisa y se va.
			int larga = Math.round((cual == ROCE ? .05F : .02F + .035F * f) * HZ);
			t.i = this.azar.nextInt(Math.max(1, x.length - larga - HZ / 5));
			t.entra = 0;
			t.sube = 1 / ((cual == ROCE ? .04F : ENTRA) * HZ);
			t.dura = larga;
			if (cual != ROCE) {
				Toque sigue = new Toque(x, cual, t.paso, nivel * SIGUEN, g.lado, t.abre, t.espera);
				sigue.i = t.i + larga;
				sigue.entra = 0;
				sigue.sube = t.sube / 5;
				sigue.dura = larga;
				sigue.seVa = TIEMBLA;
				this.suenan.add(sigue);
			}
		}
		if (cual <= AMBOS) {
			for (Toque q : this.suenan) {
				if (q.mano == cual || cual == AMBOS || q.mano > AMBOS) {
					q.apagar(this.ficha.corta);
				}
			}
		}
		if (this.suenan.size() >= CABEN) {
			this.suenan.stream().filter(q -> q.cae == 1).findFirst().ifPresent(q -> q.apagar(.02F));
		}
		this.suenan.add(t);
		return false;
	}

	/** Lo que viene ahora en un redoble. @return lo que dura, en segundos */
	private float redobla() {
		float f = this.redoble, baila = 1 + .035F * (float) this.azar.nextGaussian();
		this.turno++;
		switch (this.clave) {
			case "tambor" -> {
				// El palillo se deja caer y rebota solo, cada vez más flojo, mientras baja el otro.
				for (int k = 0; k < REBOTES.length; k++) {
					this.dar(REDOBLE, f * (.86F + (this.turno % 2) * .05F) - .05F * k, REBOTES[k] * baila * (1 + .04F * (float) this.azar.nextGaussian()));
				}
				return MANO * baila;
			}
			case "castanuelas" -> {
				if (this.turno % 5 == 0) {
					this.dar(ABAJO, f * .9F, 0);
				} else {
					this.dar(REDOBLE, f * (.72F + .07F * (this.turno % 5)), 0);
				}
				return DEDO * baila;
			}
			default -> {
				this.dar(REDOBLE, f * (.8F + .2F * this.azar.nextFloat()), 0);
				return .04F * baila;
			}
		}
	}

	private void hacer() {
		Gesto g;
		while ((g = this.cola.peek()) != null) {
			switch (g.que) {
				case NOTA -> {
					if (g.n == REDOBLE) {
						this.redoble = g.fuerza;
					} else if (g.n == ROCE) {
						this.roce = g.fuerza;
					} else if (g.n == AMBOS && (this.ficha.golpes.length <= AMBOS || this.ficha.golpes[AMBOS] == null)) {
						// Una mano nunca llega exactamente a la vez que la otra.
						this.dar(ABAJO, g.fuerza, g.tarda / 1000);
						this.dar(ARRIBA, g.fuerza * .92F, g.tarda / 1000 + .005F + .006F * this.azar.nextFloat());
					} else if (this.dar(g.n, g.fuerza, g.tarda / 1000) && ++this.espera < PACIENCIA) {
						return;
					}
					this.espera = 0;
				}
				case SUELTA -> {
					this.redoble = g.n == REDOBLE ? 0 : this.redoble;
					this.roce = g.n == ROCE ? 0 : this.roce;
				}
				case CALLA -> {
					this.redoble = this.roce = 0;
					this.suenan.forEach(t -> t.apagar(this.ficha.calla));
				}
				default -> {
				}
			}
			this.cola.poll();
		}
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		this.hacer();
		for (this.falta = Math.max(0, this.falta - cuantas); this.redoble > 0 && this.falta < cuantas; ) {
			this.falta += Math.round(this.redobla() * HZ);
		}
		for (this.faltaRoce = Math.max(0, this.faltaRoce - cuantas); this.roce > 0 && this.faltaRoce < cuantas; ) {
			this.dar(ROCE, this.roce, 0);
			this.faltaRoce += Math.round((.022F + .012F * this.azar.nextFloat()) * HZ);
		}
		Arrays.fill(izq, 0, cuantas, 0);
		Arrays.fill(der, 0, cuantas, 0);
		this.suenan.removeIf(t -> !t.suma(izq, der, cuantas));
		for (int i = 0; i < cuantas; i++) {
			float x = Math.max(Math.abs(izq[i]), Math.abs(der[i]));
			this.pico += (x - this.pico) * (x > this.pico ? .05F : .0004F);
			if (this.pico > CONTIENE) {
				float g = (CONTIENE + (this.pico - CONTIENE) * CUANTO) / this.pico;
				izq[i] *= g;
				der[i] *= g;
			}
		}
		this.callada = this.suenan.isEmpty() && this.cola.isEmpty() && this.redoble == 0 && this.roce == 0;
	}
}
