package gg.calvos.craft.musica;

import java.util.Arrays;
import java.util.Random;

/**
 * Un silbato de los que llevan dentro una bolita. El aire pita a casi tres mil hercios, y la bolita, que da vueltas empujada por él, tapa la ventana en cada una:
 * de ahí el trino. Cuanto más fuerte se sopla, más deprisa gira. Las medidas son de un silbato metálico de verdad.
 */
public final class Silbato implements Instrumento {
	private static final float HERCIOS = 2850, VOLUMEN = .21F;
	/** Lo que se oyen los armónicos, del segundo al quinto. */
	private static final float[] ARMONICOS = {.085F, .058F, .072F, .03F};
	/** Lo que tarda en llegar el aire y en irse, en segundos. */
	private static final float LLEGA = .012F, SE_VA = .05F;

	private final Random azar = new Random();
	private volatile float fuerza;
	private volatile boolean sopla;
	private float aire, bolita, vueltas = 40, tapa = .7F, fase, sopladas, a, b, c, d, agudo;
	private final Ahogo ahogo = new Ahogo(this.azar);
	private boolean soplaba;
	private volatile boolean callada = true;

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.sopla = que == NOTA;
		if (this.sopla) {
			this.fuerza = fuerza;
			this.callada = false;
		}
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		boolean sopla = this.sopla;
		if (sopla) {
			this.ahogo.sopla(this.fuerza, cuantas / (float) HZ);
		} else if (this.soplaba) {
			this.ahogo.corta();
		}
		this.soplaba = sopla;
		// Sin aire, la bolita ya casi no da vueltas y el pitido se cae.
		float queda = 1 - this.ahogo.cuanto() * (.72F + .2F * (this.ahogo.decibelios() / 15 - 1));
		float hasta = sopla ? (.3F + .7F * this.fuerza) * queda : 0, tarda = 1 - (float) Math.exp(-1 / ((sopla ? LLEGA : SE_VA) * HZ));
		if (this.callada) {
			Arrays.fill(izq, 0, cuantas, 0);
			Arrays.fill(der, 0, cuantas, 0);
			return;
		}
		for (int i = 0; i < cuantas; i++) {
			this.aire += (hasta - this.aire) * tarda;
			float p = this.aire, ruido = (float) this.azar.nextGaussian();
			// La bolita: una vuelta tras otra, nunca iguales.
			this.bolita += this.vueltas * p / HZ;
			if (this.bolita >= 1) {
				this.bolita--;
				this.vueltas = (26 + 46 * p) * Math.clamp(1 + .3F * (float) this.azar.nextGaussian(), .45F, 1.8F);
				this.tapa = Math.clamp(.7F + .28F * (float) this.azar.nextGaussian(), .1F, .97F);
			}
			float k = (float) Math.exp(2.3 * (Math.cos(2 * Math.PI * this.bolita) - 1));
			this.sopladas += (ruido - this.sopladas) * .004F;
			float hz = HERCIOS * (.8F + .2F * Math.min(1, p * 4)) * (.965F + .05F * p) * (1 + .044F * this.tapa * (.32F - k) * 1.35F + .09F * this.sopladas);
			this.fase += hz / HZ;
			this.fase -= (int) this.fase;
			double w = 2 * Math.PI * this.fase;
			float tono = (float) Math.sin(w), cuanto = p * p * (1 - this.tapa * k);
			for (int h = 0; h < ARMONICOS.length; h++) {
				tono += ARMONICOS[h] * (.5F + .5F * p) * (float) Math.sin(w * (h + 2));
			}
			// El aire que se escapa: suena sobre todo alrededor del pitido, y un poco por encima.
			float r = .955F, y = (ruido - this.agudo) * .034F + 2 * r * (float) Math.cos(2 * Math.PI * HERCIOS / HZ) * this.a - r * r * this.b;
			this.b = this.a;
			this.a = y;
			this.agudo += .6F * (ruido - this.agudo);
			float sale = (tono * cuanto + y * p * (.35F + .3F * k) + (ruido - this.agudo) * .1F * p) * VOLUMEN + this.ahogo.bocanada();
			izq[i] = sale;
			der[i] = sale;
		}
		if (!this.sopla && this.aire < 1e-3F && !this.ahogo.jadea()) {
			this.aire = 0;
			this.callada = true;
		}
	}
}
