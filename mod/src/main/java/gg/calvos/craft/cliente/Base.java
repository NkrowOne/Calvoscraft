package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;

/** La base de una canción cuando el tiempo lo lleva quien toca ({@link Avance}, {@link Golpeo}): suena aquí, y a los demás se les cuenta cada golpe y, de vez en cuando, por dónde va. */
final class Base {
	/** Saltar una pizca al llegar el golpe se nota menos que quedarse esperándolo. */
	private static final float PEREZA = .97F;

	private final Timbre timbre;
	private final Tema tema;
	private final Apuntes apuntes;
	private long contada;
	private boolean anda;

	Base(Timbre timbre, Tema tema, Apuntes apuntes) {
		this.timbre = timbre;
		this.tema = tema;
		this.apuntes = apuntes;
	}

	/** Un golpe: salta a ese momento y sigue hasta la nota que viene. @param ms en milésimas; @param tempo cuánto más despacio que la grabada va quien toca */
	void lleva(int ms, float tempo) {
		if (!this.anda || Orquesta.yo(this.timbre).prepara() < 0) {
			this.cuenta(ms);
		}
		this.anda = true;
		int prisa = Math.round(PEREZA / tempo * Tema.PRISA);
		Orquesta.yo(this.timbre).lleva(ms, prisa);
		this.apuntes.tema(-prisa, ms);
	}

	/** Mientras suena, para quien acabe de llegar. */
	void sigue(float ms) {
		if (this.anda && Solista.ahora() - this.contada > Orquesta.CUENTA) {
			this.cuenta((int) ms);
		}
	}

	private void cuenta(int ms) {
		this.contada = Solista.ahora();
		Orquesta.yo(this.timbre).tema(this.tema.numero(), ms);
		this.apuntes.tema(this.tema.numero(), ms);
	}

	/** Se va apagando. */
	void deja() {
		if (this.anda) {
			this.anda = false;
			Orquesta.yo(this.timbre).tema(Tema.NINGUNO, 0);
			this.apuntes.tema(Tema.NINGUNO, 0);
		}
	}

	boolean anda() {
		return this.anda;
	}
}
