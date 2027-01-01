package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;

/**
 * Tocar una canción con su base en un instrumento de teclas ({@link TecladoMusical}). Las notas caen sin esperar a nadie, y una está acertada si su tecla se pulsa
 * más o menos a tiempo. En cualquier octava vale, y suena hasta donde dura aunque se suelte antes: está pensado para quien no ha tocado nunca.
 */
final class Lectura {
	/** En milésimas: lo que se puede adelantar o retrasar quien toca, y desde cuándo se enciende la tecla que viene. */
	private static final int VALE = 210, AVISA = 650;

	final Tema tema;
	private final Timbre timbre;
	private final Apuntes apuntes;
	private final boolean[] bien;
	private Curso curso;
	private float pos;
	private int van, aciertos;
	private boolean acabada;

	Lectura(Timbre timbre, Tema tema, Apuntes apuntes) {
		this.timbre = timbre;
		this.tema = tema;
		this.apuntes = apuntes;
		this.bien = new boolean[tema.cuantas()];
		TemaAbierto.de(tema);
	}

	/** Empieza en cuanto el sonido está abierto, y después sigue a lo que se oye. */
	void avanza(float dt) {
		if (this.acabada) {
			return;
		}
		if (this.curso == null) {
			if (TemaAbierto.de(this.tema).audio() != null) {
				this.curso = new Curso(this.timbre, this.tema, this.apuntes);
			}
			return;
		}
		this.pos = this.curso.avanza(dt);
		while (this.van < this.bien.length && this.pos > this.tema.empieza(this.van) + VALE) {
			this.van++;
		}
		this.acabada = this.pos >= this.tema.dura();
	}

	void deja() {
		if (this.curso != null && !this.acabada) {
			this.curso.deja();
		}
		this.acabada = true;
	}

	/** Se ha pulsado una tecla. @return la nota de la canción que era, o -1 */
	int pulsa(int n) {
		int suya = -1;
		for (int i = this.van; i < this.bien.length && this.tema.empieza(i) - this.pos < VALE; i++) {
			if (!this.bien[i] && (this.tema.nota(i) - n) % 12 == 0 && (suya < 0 || Math.abs(this.tema.empieza(i) - this.pos) < Math.abs(this.tema.empieza(suya) - this.pos))) {
				suya = i;
			}
		}
		if (suya >= 0) {
			this.bien[suya] = true;
			this.aciertos++;
		}
		return suya;
	}

	/** Lo que falta para que acabe la nota acertada que suena en esa tecla, en milésimas. */
	int sostiene(int n) {
		for (int i = Math.min(this.van, this.bien.length - 1); i >= 0 && i >= this.van - 2; i--) {
			if (this.bien[i] && (this.tema.nota(i) - n) % 12 == 0) {
				return Math.max(0, Math.round(this.tema.acaba(i) - this.pos));
			}
		}
		return 0;
	}

	/** De 0 a 1, lo cerca que está de tocar esa tecla. */
	float viene(int n) {
		for (int i = this.van; i < this.bien.length && this.tema.empieza(i) - this.pos < AVISA; i++) {
			if (!this.bien[i] && this.tema.nota(i) == n) {
				return Luces.suave(1 - Math.max(0, this.tema.empieza(i) - this.pos) / AVISA);
			}
		}
		return 0;
	}

	boolean bien(int i) {
		return this.bien[i];
	}

	float pos() {
		return this.pos;
	}

	boolean acabada() {
		return this.acabada;
	}

	String indicacion() {
		return this.acabada ? "Haz clic en su nombre para repetirla, o elige otra." : this.aciertos < 3 ? "Pulsa cada tecla cuando su nota llegue a ella." : "";
	}

	String resultado() {
		return Actuacion.resultado(this.aciertos, this.bien.length);
	}
}
