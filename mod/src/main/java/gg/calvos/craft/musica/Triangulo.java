package gg.calvos.craft.musica;

import java.util.Arrays;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Un triángulo. Una varilla de acero que cuelga vibra a la vez de muchas maneras, y cada una suena y se apaga a su ritmo: aquí están las veinticinco que más se oyen,
 * medidas en un triángulo de verdad (Universidad de Iowa). Según dónde se le dé, suenan más unas que otras: por eso no hay dos golpes iguales.
 */
public final class Triangulo implements Instrumento {
	/** De cada una: a cuántos hercios vibra, los segundos que tarda en apagarse, y los decibelios con los que sonó en tres golpes, uno fuerte, uno medio y uno flojo. */
	private static final float[][] MODOS = {
		{1535, 22, -38.3F, -36.2F, -46.2F}, {1926.9F, 20, -22.5F, -22, -12.1F}, {2492.8F, 13, -36.8F, -26.1F, -21.1F}, {2629.3F, 5.8F, -20.2F, -29.3F, -31.5F}, {3757.6F, 10.4F, -1.2F, -14, -11.2F},
		{3913, 9, -15.6F, -9.7F, -2.9F}, {4734.7F, 7, -15.6F, -27.4F, -24.3F}, {5485.6F, 6, -22.8F, -22.8F, -22.5F}, {6223.5F, 4.1F, -20, -14, -16.2F}, {7043.2F, 2.3F, -28, -46, -4.9F},
		{7461.5F, 3.8F, -38.1F, -25.3F, -22.3F}, {8000.8F, 4.1F, -3.1F, -2.7F, -2.9F}, {8711.4F, 2, -11.7F, -4.5F, -4.6F}, {8873.9F, 2.2F, -23.9F, -10.6F, -13.2F}, {10246, 2.2F, 0, -.3F, 0},
		{10814.1F, 2, -16.2F, 0, -2.6F}, {12141.2F, 2.1F, -21.6F, -9.5F, -19.7F}, {13021.9F, 1.6F, -24.2F, -17.7F, -23.8F}, {13171.2F, 1.7F, -16.8F, -2.1F, -24}, {14317.7F, 2.3F, -28.4F, -14.8F, -28.3F},
		{15229, 1.3F, -28.1F, -30.1F, -20}, {15583, 1.8F, -35.3F, -37.2F, -24.9F}, {17859.5F, 1.6F, -30.9F, -21.4F, -12.8F}, {18145.5F, 1.1F, -30.6F, -23.1F, -23.6F}, {19564, 1.8F, -29.3F, -19.7F, -47}
	};
	private static final int N = MODOS.length;
	private static final float VOLUMEN = .125F;
	/** Los decibelios que hay entre un golpe flojo y uno fuerte, y hasta qué hercios llegan los más flojos. */
	private static final float MARGEN = 25, OSCURO = 5200;
	/** Lo que tarda la mano en apagarlo: en segundos, hasta un tercio. */
	private static final float MANO = .075F;
	/** Cuánto se come el batidor al volver a tocarlo. */
	private static final float ROCE = .8F;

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
	private float golpe, seco, agudo, medio;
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
		// Entre dos de los golpes medidos, cada vez en un sitio.
		int uno = lado == Percusion.ARRIBA ? 3 : 2, otro = 2 + (uno - 1 + this.azar.nextInt(2)) % 3;
		float entre = .15F + .7F * this.azar.nextFloat();
		for (int k = 0; k < N; k++) {
			float hz = MODOS[k][0], dB = MODOS[k][uno] * (1 - entre) + MODOS[k][otro] * entre + 2.5F * (float) this.azar.nextGaussian();
			double a = nivel * Math.pow(10, dB / 20) / Math.sqrt(1 + Math.pow(hz / hasta, 4)), p = 2 * Math.PI * this.azar.nextFloat();
			this.x[k] = this.x[k] * ROCE + a * Math.cos(p);
			this.y[k] = this.y[k] * ROCE + a * Math.sin(p);
		}
		this.golpe = nivel * 1.5F * (.4F + .6F * f);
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
