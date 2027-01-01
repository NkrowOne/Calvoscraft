package gg.calvos.craft.musica;

import java.util.Arrays;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Un triángulo. Una varilla de acero que cuelga vibra a la vez de muchas maneras, y cada una suena y se apaga a su ritmo: aquí están las 43 que más se oyen,
 * medidas en un triángulo de verdad, de veinte centímetros (Universidad de Iowa). Según dónde se le dé, suenan más unas que otras: por eso no hay dos golpes iguales.
 */
public final class Triangulo implements Instrumento {
	/** De cada una: a cuántos hercios vibra, los segundos que tarda en apagarse, y los decibelios con los que sonó en dos golpes, uno fuerte y uno medio. */
	private static final float[][] MODOS = {
		{1325.9F, 14.8F, -33.2F, -36.2F}, {1367.5F, 12.7F, -38.9F, -50.4F}, {1496.5F, 14.8F, -22.6F, -33.7F}, {1519.4F, 3.9F, -22.8F, -36.1F}, {2476.7F, 14.6F, -37.1F, -37.8F}, {2805.9F, 7.3F, -32.3F, -31.9F},
		{3195.4F, 10.2F, -29.4F, -29.6F}, {3454.8F, 10, -32.9F, -49.3F}, {3997.4F, 6.8F, -16.7F, -31.2F}, {4030.4F, 15.7F, -22.4F, -20}, {4182.3F, 6.1F, -39.1F, -41.6F}, {4201.6F, 4.9F, -9.7F, -21.2F},
		{4381.8F, 7, -21.7F, -34}, {5565.3F, 1.9F, -27.4F, -31.2F}, {5585, 4.4F, -17.1F, -2.5F}, {5695.6F, 4.3F, -26.9F, -35.4F}, {5715.1F, 3.8F, -1, -10.8F}, {6878.8F, 3.7F, -18, -32.1F},
		{6896.3F, 3.3F, -1.3F, -8.4F}, {6956.3F, 4.1F, -35, -43.5F}, {6980.5F, 3.5F, -7, -8.1F}, {7141.5F, 3.4F, -16.8F, -10.9F}, {7778.2F, 1.5F, 0, -3.3F}, {8273.5F, 2, -1.6F, 0},
		{9330.5F, 2.1F, -11, -20.5F}, {9429.4F, 1.8F, -18.3F, -23.6F}, {10177.2F, 1.4F, -39.3F, -26.2F}, {11170.2F, 2, -12.8F, -16.9F}, {12105.3F, 1.6F, -6.4F, -11.9F}, {12480.5F, 1.5F, -10.1F, -15.4F},
		{12504.2F, 2.1F, -14.7F, -5.5F}, {12521.6F, 2, -19.3F, -22}, {12827.7F, 2.7F, -19.7F, -26.2F}, {13007.9F, 1.8F, -7, -5.1F}, {14640.3F, 2.1F, -17.6F, -21.4F}, {14791.5F, 1.4F, -7.6F, -6.7F},
		{15353, 1.6F, -20.7F, -18.4F}, {16305.4F, 1.5F, -24, -10.5F}, {17348.8F, 1.4F, -8.6F, -10.2F}, {17630.1F, 1.4F, -22.5F, -20.6F}, {18191.5F, 1, -30, -22.1F}, {20438.4F, 1.8F, -14.7F, -50.4F},
		{21802.5F, 1.6F, -19.6F, -31.4F}
	};
	private static final int N = MODOS.length;
	private static final float VOLUMEN = .125F;
	/** Los decibelios que hay entre un golpe flojo y uno fuerte, y hasta qué hercios llegan los más flojos. */
	private static final float MARGEN = 25, OSCURO = 5200;
	/** Lo que tarda la mano en apagarlo: en segundos, hasta un tercio. */
	private static final float MANO = .075F;
	/** Cuánto se come el batidor al volver a tocarlo. */
	private static final float ROCE = .8F;
	/** Lo que se oye de más justo al darle, y lo que queda de eso en cada muestra: se va en doce milésimas. */
	private static final float BRIO = 1.1F, BRIO_QUEDA = .99811F;

	private record Gesto(byte que, int n, float fuerza, int tarda) {
	}

	private final Queue<Gesto> cola = new ConcurrentLinkedQueue<>();
	private final Random azar = new Random();
	/** Cada una es un punto que da vueltas y se va acercando al centro. */
	private final double[] x = new double[N], y = new double[N], cos = new double[N], sen = new double[N];
	/** Lo que llega de cada una a cada oído, que cambia despacio: el triángulo cuelga de un hilo y se balancea. */
	private final float[] izq = new float[N], der = new float[N], fase = new float[N];
	private float mece, balancea;
	/** El chasquido del batidor. */
	private float golpe, seco, agudo, medio, brio;
	private double mano = 1, apaga = 1;
	/** Las muestras que faltan para el siguiente gesto, o -1 si aún no se ha mirado. */
	private int espera = -1;
	private volatile boolean callada = true;

	public Triangulo() {
		for (int k = 0; k < N; k++) {
			double w = 2 * Math.PI * MODOS[k][0] / HZ, r = Math.exp(-6.908 / (MODOS[k][1] * HZ));
			this.cos[k] = r * Math.cos(w);
			this.sen[k] = r * Math.sin(w);
			this.fase[k] = (float) (this.azar.nextFloat() * 2 * Math.PI);
		}
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.gesto(que, n, fuerza, dobla, 0);
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
		this.callada = false;
		this.cola.add(new Gesto(que, n, fuerza, Math.round(tarda / 1000 * HZ)));
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	/** @param lado en qué lado se le da: cada uno tiene su color */
	private void dar(int lado, float fuerza) {
		float f = Math.clamp(fuerza * (1 + .05F * (float) this.azar.nextGaussian()), .03F, 1);
		float nivel = VOLUMEN * (float) Math.pow(10, -MARGEN * (1 - f) / 20), hasta = OSCURO * (float) Math.pow(2, 2.3 * f);
		// Entre los dos golpes medidos, cada vez en un sitio.
		float entre = (lado == Percusion.ARRIBA ? .5F : .05F) + .45F * this.azar.nextFloat();
		for (int k = 0; k < N; k++) {
			float hz = MODOS[k][0], dB = MODOS[k][2] * (1 - entre) + MODOS[k][3] * entre + 2.5F * (float) this.azar.nextGaussian();
			double a = nivel * Math.pow(10, dB / 20) / Math.sqrt(1 + Math.pow(hz / hasta, 4)), p = 2 * Math.PI * this.azar.nextFloat();
			this.x[k] = this.x[k] * ROCE + a * Math.cos(p);
			this.y[k] = this.y[k] * ROCE + a * Math.sin(p);
		}
		this.golpe = nivel * 1.5F * (.4F + .6F * f);
		this.brio = BRIO * f;
		this.balancea = Math.min(1, this.balancea + .5F * f);
		this.apaga = 1;
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		Arrays.fill(izq, 0, cuantas, 0);
		Arrays.fill(der, 0, cuantas, 0);
		this.mece += cuantas / (float) HZ;
		this.balancea *= (float) Math.exp(-cuantas / (2.5 * HZ));
		for (int k = 0; k < N; k++) {
			float va = .34F * this.balancea * (float) Math.sin(this.fase[k] + this.mece * (13 + k % 5));
			this.izq[k] = 1 + va + .25F * (float) Math.sin(this.fase[k]);
			this.der[k] = 1 - va - .25F * (float) Math.sin(this.fase[k]);
		}
		double queda = 0;
		for (int i = 0; i < cuantas; i++) {
			Gesto g;
			while ((g = this.cola.peek()) != null) {
				this.espera = this.espera < 0 ? g.tarda : this.espera;
				if (this.espera-- > 0) {
					break;
				}
				this.cola.poll();
				this.espera = -1;
				if (g.que == NOTA) {
					this.dar(g.n, g.fuerza);
				} else if (g.que == CALLA) {
					this.apaga = Math.exp(-1 / (MANO * HZ));
				}
			}
			// La mano se posa poco a poco.
			this.mano += (this.apaga - this.mano) * .002;
			double a = 0, b = 0;
			for (int k = 0; k < N; k++) {
				double x = (this.x[k] * this.cos[k] - this.y[k] * this.sen[k]) * this.mano;
				this.y[k] = (this.x[k] * this.sen[k] + this.y[k] * this.cos[k]) * this.mano;
				this.x[k] = x;
				a += x * this.izq[k];
				b += x * this.der[k];
			}
			a *= 1 + this.brio;
			b *= 1 + this.brio;
			this.brio *= BRIO_QUEDA;
			if (this.golpe > 1e-6F) {
				// Ruido entre los tres y los doce mil hercios, de un par de milésimas.
				float r = (float) this.azar.nextGaussian() * this.golpe;
				this.agudo += .82F * (r - this.agudo);
				this.medio += .35F * (this.agudo - this.medio);
				this.seco = this.agudo - this.medio;
				this.golpe *= .9915F;
				a += this.seco;
				b += this.seco;
			}
			izq[i] = (float) a;
			der[i] = (float) b;
			queda = Math.max(queda, Math.abs(a));
		}
		this.callada = this.cola.isEmpty() && queda < 1.5e-4 && this.golpe < 1e-4;
		if (this.callada) {
			Arrays.fill(this.x, 0);
			Arrays.fill(this.y, 0);
		}
	}
}
