package gg.calvos.craft.musica;

/**
 * La mano que sube y baja al tocar, sin escalones. Lo que suena lo elige el dedo ({@link Dedo}), que va de nota en nota.
 * En cuanto se queda quieta, acaba de ponerse sola en la nota más cercana. Las alturas van como en MIDI, con decimales.
 */
public final class Mano {
	/** Lo que puede pasarse por los extremos, en semitonos. */
	private static final float MARGEN = .45F;
	/** En semitonos por segundo: más despacio, no va a ninguna parte. En semitonos: lo que se recuerda de lo que se ha movido, y hasta dónde es solo que le tiembla el pulso. */
	private static final float DESPACIO = 1.2F, RECUERDA = .06F, TIEMBLA = .035F;
	/** Lo que tarda en llegar a la nota cuando se queda quieta, y lo que tarda en empezar a ir hacia ella con ganas, en segundos. */
	private static final float AFINA = .07F, EMPIEZA = .09F;
	/** Cuánto más cerca parece la nota a la que conviene ir. */
	private static final float CONVIENE = .65F;

	/** Algo que va hacia un sitio como lo haría una mano: sale despacio, coge velocidad y llega despacio. */
	private static final class Muelle {
		float x, lleva;
		boolean tira;

		/** @param tarda lo que tarda en recorrer la mayor parte, en segundos */
		void ve(float meta, float dt, float tarda) {
			float w = 2.15F / tarda, falta = this.x - meta, e = (float) Math.exp(-w * dt), k = (this.lleva + w * falta) * dt;
			this.x = meta + (falta + k) * e;
			this.lleva = (this.lleva - w * k) * e;
			this.tira = true;
		}

		/** Si ya no tira nadie de él, pierde la velocidad. */
		void descansa() {
			this.lleva = this.tira ? this.lleva : 0;
			this.tira = false;
		}
	}

	private final int[] escala;
	private final Muelle donde = new Muelle();
	private float movida, quieta;

	/** @param escala las notas con las que se afina, de grave a aguda */
	public Mano(float donde, int... escala) {
		this.escala = escala;
		this.donde.x = this.cabe(donde);
	}

	private float cabe(float altura) {
		return Math.clamp(altura, this.escala[0] - MARGEN, this.escala[this.escala.length - 1] + MARGEN);
	}

	/** El ratón la mueve: antes que nada, en cada imagen. @param sube cuántos semitonos; @param dt los segundos que han pasado */
	public void mueve(float sube, float dt) {
		this.donde.descansa();
		this.donde.x = this.cabe(this.donde.x + sube);
		this.movida = Math.clamp(this.movida + Math.abs(sube) - DESPACIO * dt, 0, RECUERDA);
		this.quieta = Math.clamp(this.quieta + (this.movida > TIEMBLA ? -6 : 1) * dt, 0, EMPIEZA);
	}

	/** Si está quieta, se afina. @param conviene la nota a la que conviene ir, o -1 */
	public void afina(float dt, int conviene) {
		if (this.quieta > 0) {
			this.donde.ve(this.nota(conviene), dt, AFINA * EMPIEZA / this.quieta);
		}
	}

	/** La llama una nota. @param tarda lo que tarda en recorrer la mayor parte, en segundos */
	public void atrae(float nota, float dt, float tarda) {
		this.donde.ve(nota, dt, tarda);
	}

	/** No la deja salir de entre esas dos alturas. */
	public void limita(float una, float otra) {
		this.donde.x = Math.clamp(this.donde.x, Math.min(una, otra), Math.max(una, otra));
	}

	/** La altura a la que está. */
	public float donde() {
		return this.donde.x;
	}

	private int nota(int conviene) {
		int mejor = this.escala[0];
		float suyo = Float.MAX_VALUE;
		for (int n : this.escala) {
			float d = Math.abs(n - this.donde.x) * (n == conviene ? CONVIENE : 1);
			if (d < suyo) {
				suyo = d;
				mejor = n;
			}
		}
		return mejor;
	}
}
