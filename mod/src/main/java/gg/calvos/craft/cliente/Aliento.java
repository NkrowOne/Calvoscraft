package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;

/**
 * El aire de quien toca algo que se sopla. Se gasta mientras suena, más cuanto más fuerte, y vuelve en cuanto se calla. Cuando queda poco, la nota flojea y tiembla; al acabarse
 * se corta, y no vuelve hasta que se suelta el clic y se toma aire. Cada canción pide el suyo: quien suelta el clic en sus silencios termina la frase más larga con lo justo y
 * llega siempre al final; quien no lo suelta nunca, se ahoga.
 */
final class Aliento {
	/** La fuerza de serie, con la que dura lo que dice {@link Timbre#aguanta}. */
	private static final float NORMAL = .62F;
	/** Qué parte del aire queda cuando empieza a flojear y cuando ya no sostiene la nota, y la fuerza que le queda entonces. */
	private static final float FLOJEA = .31F, AHOGA = .2F, FLOJO = .15F;
	/**
	 * En segundos: lo que se tarda en llenar del todo los pulmones y lo que pasa callado antes de empezar a tomar aire, para que separar dos notas no sea respirar; en una canción que no
	 * para, menos. Tras quedarse sin nada, cuánto hace falta para volver a soplar.
	 */
	private static final float LLENA = .8F, PAUSA = .1F, SIN_PAUSA = .03F, VUELVE = .3F;
	/** Qué parte del aire se gasta, como mucho, en una canción: antes de que flojee. Y si no para nunca, que no se note. */
	private static final float CANCION = .68F, SIN_PARAR = .3F;
	/** En milésimas: lo que dura al menos un descanso, lo que se pierde de él en soltar y volver a pulsar, y lo que se puede tocar entre dos antes de que una canción sea de las que no paran. */
	private static final int DESCANSO = 150, MANO = 70, SEGUIDO = 20_000;
	/** Qué parte del aire queda cuando conviene avisar a quien deja pasar los descansos sin soltar. */
	private static final float AVISA = .55F;

	/** Lo que queda, de 0 a 1, lo que dura lleno, en segundos, o 0 si no se acaba, lo que dura tocando las notas de la canción elegida, y cuánto hace que no suena. */
	private float queda = 1, dura, cancion, callado = 1;
	/** Cuánto lleva callado con el clic apretado, en segundos, y si ya ha dejado pasar así un descanso. */
	private float aprieta;
	private boolean pasado;
	/** Si se ha quedado sin nada y aún no ha soltado, si todavía no ha tomado bastante, y si la canción no para nunca: en esas se respira entre nota y nota, también sin soltar. */
	private boolean cortado, toma, seguida;

	/** Otro instrumento, u otra cosa que tocar con él. @param cancion la que se va a seguir, o null */
	void elegir(Timbre t, Tema cancion) {
		this.dura = this.cancion = t.aguanta();
		this.seguida = this.dura > 0 && cancion != null && seguido(cancion) > SEGUIDO;
		while (this.dura > 0 && cancion != null && pide(cancion, this.cancion, this.seguida) > (this.seguida ? SIN_PARAR : CANCION)) {
			this.cancion *= 1.04F;
		}
		this.queda = this.callado = 1;
		this.cortado = this.toma = this.pasado = false;
	}

	/** Lo que se gasta en un segundo con esa fuerza, respecto a la de serie. */
	private static float gasto(float fuerza) {
		return .45F + .55F * (float) Math.pow(fuerza / NORMAL, 1.7);
	}

	/** Lo más que se toca en ella entre dos descansos, en milésimas. */
	private static int seguido(Tema t) {
		int desde = t.cuantas() == 0 ? 0 : t.empieza(0), mas = 0;
		for (int i = 0; i < t.cuantas(); i++) {
			mas = Math.max(mas, t.acaba(i) - desde);
			if (i + 1 < t.cuantas() && t.empieza(i + 1) - t.acaba(i) >= DESCANSO) {
				desde = t.empieza(i + 1);
			}
		}
		return mas;
	}

	/** Qué parte del aire se llega a gastar al tocarla entera, respirando solo en sus silencios, o entre todas sus notas. Puede pasar de 1. @param dura lo que dura lleno, en segundos */
	private static float pide(Tema t, float dura, boolean siempre) {
		float falta = 0, mas = 0;
		for (int i = 0; i < t.cuantas(); i++) {
			falta += (t.acaba(i) - t.empieza(i)) / 1000F / dura;
			mas = Math.max(mas, falta);
			int calla = i + 1 < t.cuantas() ? t.empieza(i + 1) - t.acaba(i) : 0;
			if (siempre || calla >= DESCANSO) {
				falta = Math.max(0, falta - Math.max(0, siempre ? calla / 1000F - SIN_PAUSA : (calla - MANO) / 1000F - PAUSA) / LLENA);
			}
		}
		return mas;
	}

	/** Un instante en el que se quiere que suene. @param fuerza con la que se sopla @return con la que suena, o 0 si no hay aire */
	float sopla(float fuerza, float dt) {
		return this.gasta(fuerza, dt, gasto(fuerza) / this.dura);
	}

	/** Lo mismo en una nota de la canción: ahí tocar fuerte no cansa más. */
	float sigue(float fuerza, float dt) {
		return this.gasta(fuerza, dt, 1 / this.cancion);
	}

	/** @param cuanto lo que se gasta en un segundo */
	private float gasta(float fuerza, float dt, float cuanto) {
		if (this.dura <= 0) {
			return fuerza;
		}
		if (this.cortado) {
			return 0;
		}
		if (this.toma && this.queda < VUELVE) {
			this.respira(dt);
			return 0;
		}
		this.toma = false;
		this.callado = this.aprieta = 0;
		this.queda -= dt * cuanto;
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
		this.cortado = this.pasado = false;
		this.aprieta = 0;
		this.respira(dt);
	}

	/** Un instante callado entre dos notas, sin soltar el clic: sigue apretando los labios, y no entra aire. */
	void espera(float dt) {
		if (this.seguida) {
			this.respira(dt);
		} else {
			this.aprieta += dt;
			this.pasado |= this.aprieta * 1000 > DESCANSO;
		}
	}

	/** Si ha dejado pasar un descanso sin soltar y ya no le queda mucho. */
	boolean aguanta() {
		return this.pasado && !this.cortado && this.dura > 0 && this.queda < AVISA;
	}

	/** Un instante tomando aire. Con la boca del instrumento entre los labios después de quedarse sin nada, no entra. */
	void respira(float dt) {
		this.callado += dt;
		if (this.callado > (this.seguida ? SIN_PAUSA : PAUSA) && !this.cortado) {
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
