package gg.calvos.craft.musica;

/**
 * Convierte el movimiento de la mano en altura. La sigue sin escalones, como una voz: cerca de una nota la altura se pega a ella, a medio camino pasa deslizándose
 * a la siguiente y, en cuanto la mano se queda quieta, acaba de afinarse sola.
 */
public final class Iman {
	/** A partir de dónde se pasa a la siguiente: algo más de la mitad, para que no dude entre dos. */
	private static final float PASA = .54F;
	/** En notas por segundo: por debajo, la mano está quieta; por encima, ya va lanzada hacia otra. */
	private static final float QUIETA = .5F, ANDA = 1.8F, LANZADA = 11, VUELA = 30;
	/** Lo que tarda en afinarse al quedarse quieta y en soltarse al moverse, en segundos. */
	private static final float AFINA = .11F, SUELTA = .035F;
	/** Cuánto se nota la mano dentro de una nota, y cuánto se resiste a salir de ella: con más, las notas quedan más separadas. */
	private static final float CEDE = .75F, RESISTE = 1.2F;
	/** Hasta dónde atrae la nota a la que conviene ir. */
	private static final float LLAMA = 1.1F;

	private final int[] escala;
	private int paso = -1;
	private float antes, rapida, lenta, firme = 1, lugar, viaja;

	/** @param escala las notas entre las que elige, de grave a aguda */
	public Iman(int... escala) {
		this.escala = escala;
	}

	private static float entre(float x, float a, float b) {
		x = Math.clamp((x - a) / (b - a), 0, 1);
		return x * x * (3 - 2 * x);
	}

	/**
	 * @param u dónde está la mano: 0 es la primera nota de la escala, y 1,5, entre la segunda y la tercera
	 * @param dt los segundos que han pasado desde la última vez
	 * @param espera la nota a la que conviene ir, que atrae algo más, o -1
	 */
	public void mueve(float u, float dt, boolean sopla, int espera) {
		int n = this.escala.length;
		u = Math.clamp(u, -.4F, n - .6F);
		if (this.paso < 0) {
			this.antes = u;
			this.paso = Math.clamp(Math.round(u), 0, n - 1);
		}
		float v = Math.abs(u - this.antes) / Math.max(dt, .001F);
		this.antes = u;
		this.rapida += (v - this.rapida) * (1 - (float) Math.exp(-dt / .014F));
		this.lenta += (v - this.lenta) * (1 - (float) Math.exp(-dt / .05F));
		float lejos = Math.abs(u - espera);
		if (espera >= 0 && lejos < LLAMA) {
			u = espera + (u - espera) * lejos / LLAMA;
		}
		if (Math.abs(u - this.paso) > PASA) {
			this.paso = Math.clamp(Math.round(u), 0, n - 1);
		}
		float anda = sopla ? entre(this.lenta, QUIETA, ANDA) : 0;
		this.firme += (1 - anda - this.firme) * (1 - (float) Math.exp(-dt / (anda > .5F ? SUELTA : AFINA)));
		if (!sopla) {
			this.firme = 1;
		}
		this.viaja = sopla ? entre(this.rapida, LANZADA, VUELA) : 0;
		float d = u - this.paso, a = Math.min(1, 2 * Math.abs(d));
		this.lugar = Math.clamp(this.paso + d * (CEDE + (1 - CEDE) * (float) Math.pow(a, RESISTE)) * (1 - this.firme), 0, n - 1);
	}

	/** El lugar en la escala de la nota más cercana. */
	public int paso() {
		return this.paso;
	}

	/** Dónde está de verdad lo que suena, entre las notas de la escala. */
	public float lugar() {
		return this.lugar;
	}

	public int nota() {
		return this.escala[this.paso];
	}

	/** Cuánto la sube o la baja, en semitonos. */
	public float dobla() {
		int i = Math.min((int) this.lugar, Math.max(0, this.escala.length - 2));
		return this.escala[i] + (this.escala[Math.min(i + 1, this.escala.length - 1)] - this.escala[i]) * (this.lugar - i) - this.nota();
	}

	/** Lo deprisa que va hacia otra, de 0 a 1. */
	public float viaja() {
		return this.viaja;
	}
}
