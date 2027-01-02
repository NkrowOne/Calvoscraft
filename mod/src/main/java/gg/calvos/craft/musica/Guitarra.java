package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Una guitarra española grabada cuerda a cuerda. Cada cuerda da una sola nota: al volver a pulsarla o al cambiar de traste, la anterior se corta, como en una de verdad.
 * Las notas sueltas de un punteo no dicen en qué cuerda van: busca la que queda más a mano.
 */
public final class Guitarra implements Instrumento {
	/** La nota de cada cuerda al aire, de la más grave a la más aguda, y hasta qué traste se toca. */
	public static final int[] AIRE = {40, 45, 50, 55, 59, 64};
	public static final int TRASTES = 17;
	/** Los trastes grabados en cada cuerda, pulsada con fuerza y con suavidad. Las grabaciones se piden por cuerda × 100 + traste. */
	private static final int[][] FUERTES = {{0, 3, 7, 10}, {2, 7, 9, 14}, {0, 2, 5, 9, 12}, {0, 5, 8, 11}, {0, 1, 5, 8, 13}, {0, 2, 6, 10, 14}};
	private static final int[][] SUAVES = {{2, 3, 7, 8}, {2, 8, 9, 14}, {0, 4, 5, 9, 12}, {0, 5, 8, 11}, {0, 1, 6, 8, 13}, {0, 2, 6, 10, 14}};
	/** A partir de qué fuerza vale la grabación fuerte. */
	private static final float FUERTE = .6F;
	/** Lo que se oye cada cuerda, en decibelios: los bordones mandan un poco más. */
	private static final float[] NIVEL = {1.5F, 1, .5F, -.5F, 0, .5F};
	/** Lo que suena una cuerda, y cuánto más si se puntea sola: al rasguear van seis a la vez. */
	private static final float VOLUMEN = .68F, SOLA = 2;
	/** En segundos, lo que tarda en quedarse en un tercio: al volver a pulsarla, al taparla con la mano izquierda y al posar la derecha sobre todas. */
	private static final float CORTA = .004F, TAPADA = .035F, POSADA = .1F, LEVANTA = .3F;
	/** El vibrato de la mano izquierda: cuántas veces por segundo y cuántos semitonos se aparta, como mucho. */
	private static final float TIEMBLA = 5.6F, APARTA = .22F;
	/** El roce de la uña al soltar la cuerda: unos cuantos distintos, de pocas milésimas. */
	private static final float[][] ROCES = new float[12][700];
	private static final float ROCE = .15F;
	private static final int PACIENCIA = 90;
	private static final float CONTIENE = .5F, CUANTO = .4F;
	/** Una melodía suelta se oye mucho menos que un rasgueo: poco a poco se acercan, sin tocar cómo empieza y se apaga cada nota. */
	private static final float MEDIA = .07F, ACERCA = .6F, SALE = 1.25F;

	static {
		Random azar = new Random(8);
		for (int k = 0; k < ROCES.length; k++) {
			float a = 0, b = 0, c = 0, d = 0, hz = 2600 + 260 * k;
			for (int i = 0; i < ROCES[k].length; i++) {
				// Ruido entre los dos y los nueve mil hercios, con la tapa de la guitarra resonando un poco.
				float t = i / (float) HZ, x = (float) azar.nextGaussian() * Math.min(1, t / .0007F) * (float) (Math.exp(-t / .0022) + .22 * Math.exp(-t / .007));
				a += .25F * (x - a);
				b += .62F * (x - a - b);
				float r = .93F, y = b + 2 * r * (float) Math.cos(2 * Math.PI * hz / HZ) * c - r * r * d;
				d = c;
				c = y;
				ROCES[k][i] = b * .7F + y * .16F;
			}
		}
	}

	private record Gesto(byte que, int n, float fuerza, float dobla, float tarda) {
	}

	/** Una cuerda que suena. */
	private static final class Toque {
		final short[] x;
		final float[] roce;
		final int cuerda;
		final float fuerza, izq, der, rasca;
		final double suyo;
		double i, paso;
		float nivel = 1, cae = 1, abre, y;
		/** Cuántas muestras faltan para que empiece, y para que se corte. */
		int espera, corta = -1, va;

		Toque(short[] x, int cuerda, double paso, float fuerza, float abre, int espera, float[] roce, float rasca) {
			this.x = x;
			this.roce = roce;
			this.rasca = rasca;
			this.cuerda = cuerda;
			this.suyo = this.paso = paso;
			this.fuerza = fuerza;
			this.abre = abre;
			this.espera = espera;
			// Las cuerdas, un poco repartidas entre los dos oídos.
			float lado = (cuerda - 2.5F) * .07F;
			this.izq = (float) Math.sqrt(1 - lado);
			this.der = (float) Math.sqrt(1 + lado);
		}

		void apagar(float tarda) {
			this.cae = Math.min(this.cae, (float) Math.exp(-1 / (tarda * HZ)));
		}

		/** @return si sigue sonando */
		boolean suma(float[] a, float[] b, int cuantas) {
			int hay = this.x.length - 3;
			for (int k = 0; k < cuantas; k++) {
				if (this.corta >= 0 && this.corta-- == 0) {
					this.apagar(CORTA);
				}
				if (this.espera > 0) {
					this.espera--;
					continue;
				}
				int j = (int) this.i;
				if (j >= hay) {
					return false;
				}
				float r = (float) (this.i - j), c = this.x[j + 1], d = this.x[j], e = this.x[j + 2], f = this.x[j + 3];
				float u = (e - d) / 2, v = (f - c) / 2, w = c - e, s = (c + r * (u + r * (-3 * w - 2 * u - v + r * (2 * w + u + v)))) / 32768;
				this.y += (s * this.fuerza * this.nivel - this.y) * this.abre;
				float z = this.y;
				if (this.va < this.roce.length) {
					z += this.roce[this.va++] * this.rasca;
				}
				a[k] += z * this.izq;
				b[k] += z * this.der;
				this.i += this.paso;
				this.nivel *= this.cae;
				if (this.cae < 1 && this.abre > .05F) {
					// La carne del dedo se lleva antes los agudos.
					this.abre *= .9998F;
				}
			}
			return this.nivel > 2e-4F;
		}
	}

	private final Piano.Notas notas;
	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final List<Toque> suenan = new ArrayList<>();
	private final Random azar = new Random(3);
	private int espera;
	/** La nota que se puntea, o -1; en qué cuerda está, y por qué traste anda la mano izquierda. */
	private int punteada = -1, enCuerda;
	private float mano = 2, sacude, vibra, fase;
	private float pico, media = MEDIA, gana = 1;
	private volatile boolean callada = true;

	public Guitarra(Piano.Notas notas) {
		this.notas = notas;
	}

	/** Las grabaciones que usa, primero las que más. */
	public static List<Integer> tomas(boolean fuerte) {
		List<Integer> l = new ArrayList<>();
		for (int k = 0; k < 5; k++) {
			for (int c = 0; c < 6; c++) {
				int[] t = (fuerte ? FUERTES : SUAVES)[c];
				if (k < t.length) {
					l.add(100 * c + t[k]);
				}
			}
		}
		return l;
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

	private static int cercano(int[] trastes, int t) {
		int mejor = trastes[0];
		for (int q : trastes) {
			mejor = Math.abs(q - t) < Math.abs(mejor - t) ? q : mejor;
		}
		return mejor;
	}

	/** @return si hay que esperar a que se abra su grabación */
	private boolean pulsar(int c, Gesto g) {
		int t = Math.max(0, g.n - AIRE[c]);
		// Ningún golpe es igual que el anterior.
		float f = Math.clamp(g.fuerza * (1 + .05F * (float) this.azar.nextGaussian()), .04F, 1);
		boolean fuerte = f >= FUERTE;
		int cual = cercano((fuerte ? FUERTES : SUAVES)[c], t);
		short[] x = this.notas.de(100 * c + cual, fuerte);
		if (x == null) {
			int otra = cercano((fuerte ? SUAVES : FUERTES)[c], t);
			x = this.notas.de(100 * c + otra, !fuerte);
			if (x == null) {
				return true;
			}
			fuerte = !fuerte;
			cual = otra;
		}
		int espera = Math.round(g.tarda / 1000 * HZ);
		for (Toque q : this.suenan) {
			if (q.cuerda == c && q.corta < 0) {
				q.corta = espera;
			}
		}
		double paso = Math.pow(2, (t - cual + g.dobla + .012 * this.azar.nextGaussian()) / 12);
		float dB = -26 * (float) Math.pow(1 - f, 1.25F) + NIVEL[c], hz = fuerte ? 5200 + 16000 * (f - FUERTE) : 1100 + 9000 * f + 12 * g.n;
		float nivel = (g.que == NOTA ? SOLA * VOLUMEN : VOLUMEN) * (float) Math.pow(10, dB / 20);
		// En los bordones, la uña rasca el metal.
		float rasca = ROCE * nivel * f * (c < 3 ? 1.35F : .8F);
		this.suenan.add(new Toque(x, c, paso, nivel, 1 - (float) Math.exp(-2 * Math.PI * hz / HZ), espera, ROCES[this.azar.nextInt(ROCES.length)], rasca));
		return false;
	}

	/** En cuál se puntea esa nota: la que pide mover menos la mano, mejor si es la misma, y mejor cerca de la cejuela. */
	private int cuerda(int n) {
		int mejor = 0;
		float menos = Float.MAX_VALUE;
		for (int c = 0; c < AIRE.length; c++) {
			int t = n - AIRE[c];
			if (t >= 0 && t <= TRASTES) {
				float cuesta = (t == 0 ? .8F : Math.abs(t - this.mano)) + .12F * t + (c == this.enCuerda ? 0 : .6F);
				if (cuesta < menos) {
					menos = cuesta;
					mejor = c;
				}
			}
		}
		return mejor;
	}

	/** La cuerda punteada tiembla con la mano izquierda. */
	private void temblar(int cuantas) {
		this.vibra += (this.sacude - this.vibra) * Math.min(1, cuantas / (.06F * HZ));
		this.fase = (this.fase + TIEMBLA * cuantas / HZ) % 1;
		float tono = this.punteada < 0 ? 0 : APARTA * this.vibra * (float) Math.sin(2 * Math.PI * this.fase);
		for (Toque t : this.suenan) {
			if (t.corta < 0) {
				t.paso = t.suyo * (t.cuerda == this.enCuerda ? 1 + tono * .05946F : 1);
			}
		}
	}

	private void hacer() {
		Gesto g;
		while ((g = this.cola.peek()) != null) {
			int c = g.que & 7;
			if ((g.que & CUERDA) != 0) {
				if (this.pulsar(c, g) && ++this.espera < PACIENCIA) {
					return;
				}
				this.espera = 0;
			} else if (g.que == NOTA) {
				if (g.n != this.punteada) {
					int cuerda = this.cuerda(g.n);
					if (this.pulsar(cuerda, g) && ++this.espera < PACIENCIA) {
						return;
					}
					for (Toque t : this.suenan) {
						if (this.punteada >= 0 && t.cuerda == this.enCuerda && cuerda != this.enCuerda) {
							t.apagar(POSADA);
						}
					}
					this.punteada = g.n;
					this.enCuerda = cuerda;
					this.mano = g.n == AIRE[cuerda] ? this.mano : g.n - AIRE[cuerda];
				}
				this.espera = 0;
			} else if (g.que == PALANCA) {
				this.sacude = g.fuerza;
			} else if (g.que == CALLA && this.punteada >= 0) {
				// El dedo se levanta: la cuerda se apaga sin prisa.
				for (Toque t : this.suenan) {
					t.apagar(t.cuerda == this.enCuerda ? LEVANTA : POSADA);
				}
				this.punteada = -1;
			} else {
				for (Toque t : this.suenan) {
					if (g.que == CALLA) {
						t.apagar(POSADA);
					} else if (t.cuerda == c && t.corta < 0) {
						t.apagar(TAPADA);
					}
				}
			}
			this.cola.poll();
		}
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		this.hacer();
		this.temblar(cuantas);
		Arrays.fill(izq, 0, cuantas, 0);
		Arrays.fill(der, 0, cuantas, 0);
		this.suenan.removeIf(t -> !t.suma(izq, der, cuantas));
		for (int i = 0; i < cuantas; i++) {
			float x = Math.max(Math.abs(izq[i]), Math.abs(der[i]));
			this.media += (x - this.media) * (x > this.media ? .00012F : .000012F);
			this.gana += (Math.clamp((float) Math.pow(MEDIA / Math.max(this.media, .005F), ACERCA), .5F, 2) - this.gana) * .0002F;
			izq[i] *= this.gana * SALE;
			der[i] *= this.gana * SALE;
			x *= this.gana * SALE;
			this.pico += (x - this.pico) * (x > this.pico ? .012F : .00009F);
			if (this.pico > CONTIENE) {
				float g = (CONTIENE + (this.pico - CONTIENE) * CUANTO) / this.pico;
				izq[i] *= g;
				der[i] *= g;
			}
		}
		this.callada = this.suenan.isEmpty() && this.cola.isEmpty();
		if (this.callada) {
			this.media = MEDIA;
			this.gana = 1;
		}
	}
}
