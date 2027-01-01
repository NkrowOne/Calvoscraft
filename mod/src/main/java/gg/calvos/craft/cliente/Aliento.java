package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;

/**
 * El aire de quien toca algo que se sopla. Se gasta mientras suena, más cuanto más fuerte, y vuelve en cuanto se calla. Cuando queda poco, la nota flojea y tiembla; al acabarse
 * se corta, y no vuelve hasta que se suelta el clic y se toma aire. En una canción se gasta más despacio: quien la sigue respira en sus silencios y llega de sobra.
 */
final class Aliento {
	/** La fuerza de serie, con la que dura lo que dice {@link Timbre#aguanta}. */
	private static final float NORMAL = .62F;
	/** Qué parte del aire queda cuando empieza a flojear y cuando ya no sostiene la nota, y la fuerza que le queda entonces. */
	private static final float FLOJEA = .24F, AHOGA = .085F, FLOJO = .15F;
	/** En segundos: lo que se tarda en llenar del todo los pulmones y lo que pasa antes de empezar a tomar aire. Tras quedarse sin nada, cuánto hace falta para volver a soplar. */
	private static final float LLENA = 1.05F, PAUSA = .035F, VUELVE = .36F;
	/** Qué parte del aire puede llegar a gastar, como mucho, una canción tocada entera con toda la fuerza. */
	private static final float CANCION = .8F;

	/** Lo que queda, de 0 a 1, lo que dura lleno, en segundos, o 0 si no se acaba, y cuánto hace que no suena. */
	private float queda = 1, dura, callado = 1;
	/** Si se ha quedado sin nada y aún no ha soltado, y si todavía no ha tomado bastante. */
	private boolean cortado, toma;

	/** Otro instrumento, u otra cosa que tocar con él. @param cancion la que se va a seguir, o null */
	void elegir(Timbre t, Tema cancion) {
		this.dura = t.aguanta();
		while (this.dura > 0 && cancion != null && pide(cancion, this.dura / gasto(1)) > CANCION) {
			this.dura *= 1.1F;
		}
		this.queda = this.callado = 1;
		this.cortado = this.toma = false;
	}

	/** Lo que se gasta en un segundo con esa fuerza, respecto a la de serie. */
	private static float gasto(float fuerza) {
		return .45F + .55F * (float) Math.pow(fuerza / NORMAL, 1.7);
	}

	/** Qué parte del aire se llega a gastar al tocarla entera, respirando solo en sus silencios. Puede pasar de 1. @param dura lo que dura lleno, en segundos */
	private static float pide(Tema t, float dura) {
		float falta = 0, mas = 0;
		for (int i = 0; i < t.cuantas(); i++) {
			falta += (t.acaba(i) - t.empieza(i)) / 1000F / dura;
			mas = Math.max(mas, falta);
			if (i + 1 < t.cuantas()) {
				falta = Math.max(0, falta - Math.max(0, (t.empieza(i + 1) - t.acaba(i)) / 1000F - PAUSA) / LLENA);
			}
		}
		return mas;
	}

	/** Un instante en el que se quiere que suene. @param fuerza con la que se sopla @return con la que suena, o 0 si no hay aire */
	float sopla(float fuerza, float dt) {
		if (this.dura <= 0) {
			return fuerza;
		}
		if (this.cortado || this.toma && this.queda < VUELVE) {
			this.respira(dt);
			return 0;
		}
		this.toma = false;
		this.callado = 0;
		this.queda -= dt * gasto(fuerza) / this.dura;
		if (this.queda <= 0) {
			this.queda = 0;
			this.cortado = this.toma = true;
			return 0;
		}
		if (this.queda >= FLOJEA) {
			return fuerza;
		}
		if (this.queda > AHOGA) {
			float x = (this.queda - AHOGA) / (FLOJEA - AHOGA);
			return Math.min(fuerza, FLOJO) + Math.max(0, fuerza - FLOJO) * x * (2 - x);
		}
		return Math.max(.01F, Math.min(fuerza, FLOJO) * this.queda / AHOGA);
	}

	/** Un instante sin soplar. */
	void suelta(float dt) {
		this.cortado = false;
		this.respira(dt);
	}

	/** Un instante callado entre dos notas, aunque no se haya soltado el clic. */
	void respira(float dt) {
		this.callado += dt;
		if (this.callado > PAUSA) {
			this.queda = Math.min(1, this.queda + dt / LLENA);
		}
	}

	/** Si se ha quedado sin aire y hay que soltar. */
	boolean cortado() {
		return this.cortado;
	}

	/** Lo que queda, de 0 a 1. */
	float queda() {
		return this.dura <= 0 ? 1 : this.queda;
	}
}
