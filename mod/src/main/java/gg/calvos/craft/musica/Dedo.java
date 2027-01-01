package gg.calvos.craft.musica;

/**
 * El dedo que aprieta las teclas de un instrumento que no se desliza, como el acordeón. La mano sube y baja sin escalones ({@link Mano}), pero lo que suena va de nota en nota.
 * Cuando la mano va deprisa, espera a que llegue: así salta a la nota que busca sin tocar las del camino.
 */
public final class Dedo {
	/** En semitonos por segundo: más deprisa, la mano va de camino. En segundos: lo más que se espera a que llegue, y en cuánto se mide lo que corre. */
	private static final float DEPRISA = 24, ESPERA = .11F, MIDE = .02F;
	/** Cuántos semitonos más cerca tiene que estar de la otra tecla para cambiar. */
	private static final float HOLGURA = .22F;
	/** Qué parte de lo que se aparta la mano de la tecla se ve, y lo que tarda la luz en llegar, en segundos. */
	private static final float SE_VE = .3F, LLEGA = .035F;

	private final int[] escala;
	private int nota;
	private float antes, corre, espera, luz;

	/** @param escala las teclas entre las que se mueve, de grave a aguda */
	public Dedo(float donde, int... escala) {
		this.escala = escala;
		this.nota = this.cerca(donde);
		this.antes = this.luz = donde;
	}

	private int cerca(float altura) {
		int mejor = this.escala[0];
		for (int n : this.escala) {
			mejor = Math.abs(n - altura) < Math.abs(mejor - altura) ? n : mejor;
		}
		return mejor;
	}

	/** @param altura por dónde va la mano; @param pulsa si ya está sonando: si no, va a la que tenga más cerca sin esperar a nada; @param dt los segundos que han pasado */
	public void ve(float altura, boolean pulsa, float dt) {
		if (dt <= 0) {
			return;
		}
		this.corre += (Math.abs(altura - this.antes) / dt - this.corre) * (1 - (float) Math.exp(-dt / MIDE));
		this.antes = altura;
		int otra = this.cerca(altura);
		if (Math.abs(altura - this.nota) - Math.abs(altura - otra) > HOLGURA) {
			this.espera += dt;
			if (!pulsa || this.corre < DEPRISA || this.espera > ESPERA) {
				this.nota = otra;
				this.espera = 0;
			}
		} else {
			this.espera = 0;
		}
		this.alumbra(altura, dt);
	}

	/** Va a esa tecla sin esperar a la mano. */
	public void pon(int nota, float altura, float dt) {
		this.nota = nota;
		this.antes = altura;
		this.corre = this.espera = 0;
		this.alumbra(altura, dt);
	}

	private void alumbra(float altura, float dt) {
		this.luz += (this.nota + SE_VE * (altura - this.nota) - this.luz) * (1 - (float) Math.exp(-dt / LLEGA));
	}

	/** La que aprieta. */
	public int nota() {
		return this.nota;
	}

	/** Dónde se dibuja: en la tecla que suena, pero se nota hacia dónde va la mano. */
	public float luz() {
		return this.luz;
	}
}
