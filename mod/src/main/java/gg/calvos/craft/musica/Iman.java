package gg.calvos.craft.musica;

/** Convierte el movimiento de la mano en notas: se pega a la más cercana, y en los saltos largos no suenan las de en medio. */
public final class Iman {
	/** Por encima de esta velocidad, en notas por segundo, la mano todavía va de camino. */
	private static final float RAPIDO = 24;
	/** Lo que espera como mucho, en segundos, si se sopla antes de llegar a la nota, y lo que tarda en decidirse si la mano no para. */
	private static final float ESPERA = .06F, DECIDE = .12F;
	/** Lo que tarda la afinación en volver a su sitio cuando la mano se queda quieta fuera del centro de la nota. */
	private static final float VUELVE = .16F;

	private final int[] escala;
	private int paso = -1;
	private float antes, velocidad, fuera, espera, dobla, centro;
	private boolean viaja, listo;

	/** @param escala las notas entre las que elige, de grave a aguda */
	public Iman(int... escala) {
		this.escala = escala;
	}

	/**
	 * @param u dónde está la mano: 0 es la primera nota de la escala, y 1,5, entre la segunda y la tercera
	 * @param dt los segundos que han pasado desde la última vez
	 * @param espera la nota a la que conviene ir, que atrae algo más, o -1
	 */
	public void mueve(float u, float dt, boolean sopla, int espera) {
		u = Math.clamp(u, -.4F, this.escala.length - .6F);
		if (this.paso < 0) {
			this.antes = u;
			this.paso = Math.round(u);
		}
		float v = Math.abs(u - this.antes) / Math.max(dt, .001F);
		this.antes = u;
		this.velocidad += (v - this.velocidad) * Math.min(1, dt / .012F);
		int cerca = espera >= 0 && Math.abs(u - espera) < .8F ? espera : Math.clamp(Math.round(u), 0, this.escala.length - 1);
		this.centro += (u - this.centro) * Math.min(1, dt / VUELVE);
		if (!sopla) {
			this.paso = cerca;
			this.centro = u;
			this.viaja = this.listo = false;
			this.fuera = this.espera = 0;
		} else if (!this.listo) {
			this.paso = cerca;
			this.espera += dt;
			this.listo = this.velocidad <= RAPIDO || this.espera >= ESPERA;
		} else if (cerca != this.paso && Math.abs(u - this.paso) > .6F) {
			this.fuera += dt;
			this.viaja = this.velocidad >= RAPIDO && this.fuera <= DECIDE;
			if (!this.viaja) {
				this.paso = cerca;
				this.centro = cerca;
				this.fuera = 0;
			}
		} else {
			this.viaja = this.velocidad > RAPIDO;
			this.fuera = 0;
		}
		// Al llegar a cada nota y al mover la mano dentro de ella, la altura cede un poco, como con los labios; con la mano quieta queda siempre afinada.
		float d = this.viaja ? this.dobla : Math.clamp(u - this.centro, -.5F, .5F) * .7F;
		this.dobla += (d - this.dobla) * Math.min(1, dt / .022F);
	}

	/** Si ya hay una nota decidida que se pueda soplar. */
	public boolean listo() {
		return this.listo;
	}

	/** El lugar en la escala. */
	public int paso() {
		return this.paso;
	}

	public int nota() {
		return this.escala[this.paso];
	}

	/** Cuánto la sube o la baja, en semitonos. */
	public float dobla() {
		return this.dobla;
	}

	/** Si ya va hacia otra. */
	public boolean viaja() {
		return this.viaja;
	}
}
