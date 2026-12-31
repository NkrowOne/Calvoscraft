package gg.calvos.craft.musica;

import java.util.Arrays;
import java.util.Random;

/** Una sala pequeña: sin ella, el sonido parece salir de dentro de la cabeza. Convolución por bloques con la respuesta de la sala, distinta en cada oído. */
public final class Sala {
	private static final int BLOQUE = 512, N = 2 * BLOQUE;
	private static final float[] COS = new float[BLOQUE], SEN = new float[BLOQUE];
	/** La respuesta de cada oído, partida en bloques, en frecuencias. */
	private static final float[][][] RE = new float[2][][], IM = new float[2][][];
	/** Los primeros rebotes en el suelo y en las paredes: cuándo llegan a cada oído, en milisegundos, y con cuánta fuerza. */
	private static final float[][] REBOTES = {{6.7F, 7.4F, .9F}, {11.3F, 9.9F, -.62F}, {16.1F, 17.7F, .55F}, {19.8F, 21.2F, -.42F}, {23.7F, 26.1F, .44F}, {31.2F, 29.3F, -.35F}, {37.9F, 41.3F, .3F}, {46.3F, 44.2F, .24F}};

	static {
		for (int i = 0; i < BLOQUE; i++) {
			COS[i] = (float) Math.cos(2 * Math.PI * i / N);
			SEN[i] = (float) -Math.sin(2 * Math.PI * i / N);
		}
		for (int oido = 0; oido < 2; oido++) {
			float[] h = respuesta(oido);
			int partes = Math.ceilDiv(h.length, BLOQUE);
			RE[oido] = new float[partes][N];
			IM[oido] = new float[partes][N];
			for (int j = 0; j < partes; j++) {
				System.arraycopy(h, j * BLOQUE, RE[oido][j], 0, Math.min(BLOQUE, h.length - j * BLOQUE));
				transforma(RE[oido][j], IM[oido][j], false);
			}
		}
	}

	private final float[] entra = new float[N], re = new float[N], im = new float[N];
	private final float[][] sale = new float[2][BLOQUE];
	private final float[][] antesRe = new float[RE[0].length][N], antesIm = new float[RE[0].length][N];
	private int i, van;
	private float nivel;

	private static float[] respuesta(int oido) {
		float[] h = new float[(int) (Instrumento.HZ * .95F)];
		Random azar = new Random(11 + 6 * oido);
		// La cola: los agudos se apagan antes.
		float g = 0, m = 0;
		for (int i = 0; i < h.length; i++) {
			float t = i / (float) Instrumento.HZ, x = (float) azar.nextGaussian();
			g += .06F * (x - g);
			m += .35F * (x - m);
			if (t > .011F) {
				h[i] = (g * 2.2F * cae(t, 1.05F) + (m - g) * cae(t, .8F) + (x - m) * .55F * cae(t, .38F)) * Math.min(1, (t - .011F) / .03F);
			}
		}
		for (float[] r : REBOTES) {
			int q = (int) (r[oido] / 1000 * Instrumento.HZ);
			for (int j = 0; j < 40; j++) {
				h[q + j] += r[2] * 1.4F * (j < 2 ? 1 : (float) Math.exp(-j / 7F));
			}
		}
		// Sin graves, que lo emborronan.
		float grave = 0;
		double suma = 0;
		for (int i = 0; i < h.length; i++) {
			grave += .03F * (h[i] - grave);
			h[i] -= grave;
			suma += h[i] * h[i];
		}
		float k = (float) (1 / Math.sqrt(suma));
		for (int i = 0; i < h.length; i++) {
			h[i] *= k;
		}
		return h;
	}

	private static float cae(float t, float dura) {
		return (float) Math.exp(-6.9 * t / dura);
	}

	/** Transformada rápida de Fourier. */
	private static void transforma(float[] a, float[] b, boolean inversa) {
		for (int i = 1, j = 0; i < N; i++) {
			int bit = N >> 1;
			for (; (j & bit) != 0; bit >>= 1) {
				j ^= bit;
			}
			j ^= bit;
			if (i < j) {
				float t = a[i];
				a[i] = a[j];
				a[j] = t;
				t = b[i];
				b[i] = b[j];
				b[j] = t;
			}
		}
		for (int l = 2; l <= N; l <<= 1) {
			int s = N / l, m = l / 2;
			for (int i = 0; i < N; i += l) {
				for (int j = 0; j < m; j++) {
					float c = COS[j * s], e = inversa ? -SEN[j * s] : SEN[j * s];
					int u = i + j, v = u + m;
					float x = a[v] * c - b[v] * e, y = a[v] * e + b[v] * c;
					a[v] = a[u] - x;
					b[v] = b[u] - y;
					a[u] += x;
					b[u] += y;
				}
			}
		}
	}

	/** Lo que se oye en ese momento del eco, por un oído. Antes de {@link #pasa}. */
	float oido(int cual) {
		return this.sale[cual][this.i];
	}

	void pasa(float x) {
		this.entra[BLOQUE + this.i] = x;
		this.nivel = Math.max(Math.max(Math.abs(this.sale[0][this.i]), Math.abs(x)), this.nivel * .9998F);
		if (++this.i == BLOQUE) {
			this.i = 0;
			this.bloque();
		}
	}

	private void bloque() {
		int partes = this.antesRe.length;
		this.van = (this.van + partes - 1) % partes;
		float[] r = this.antesRe[this.van], m = this.antesIm[this.van];
		System.arraycopy(this.entra, 0, r, 0, N);
		Arrays.fill(m, 0);
		transforma(r, m, false);
		System.arraycopy(this.entra, BLOQUE, this.entra, 0, BLOQUE);
		Arrays.fill(this.re, 0);
		Arrays.fill(this.im, 0);
		// Los dos oídos se calculan de una vez: el izquierdo es la parte real y el derecho, la imaginaria.
		for (int j = 0; j < partes; j++) {
			float[] a = this.antesRe[(this.van + j) % partes], b = this.antesIm[(this.van + j) % partes], u = RE[0][j], v = IM[0][j], w = RE[1][j], z = IM[1][j];
			for (int q = 0; q < N; q++) {
				float ir = a[q] * u[q] - b[q] * v[q], ii = a[q] * v[q] + b[q] * u[q], dr = a[q] * w[q] - b[q] * z[q], di = a[q] * z[q] + b[q] * w[q];
				this.re[q] += ir - di;
				this.im[q] += ii + dr;
			}
		}
		transforma(this.re, this.im, true);
		for (int q = 0; q < BLOQUE; q++) {
			this.sale[0][q] = this.re[BLOQUE + q] / N;
			this.sale[1][q] = this.im[BLOQUE + q] / N;
		}
	}

	boolean callada() {
		return this.nivel < 1e-4F;
	}
}
