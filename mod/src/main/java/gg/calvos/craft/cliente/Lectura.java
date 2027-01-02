package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;

/**
 * Tocar una canción con su base en un instrumento de teclas ({@link TecladoMusical}). Las notas caen sin esperar a nadie, y una está acertada si su tecla se pulsa
 * más o menos a tiempo. En cualquier octava vale, y suena hasta donde dura aunque se suelte antes: está pensado para quien no ha tocado nunca.
 * A tu ritmo ({@link Avance}), esperan, y cualquier tecla toca la siguiente.
 * Las notas que van muy pegadas a otra suenan solas detrás de ella. Quien quiera, también puede pulsarlas.
 */
final class Lectura {
	/** En milésimas: lo que se puede adelantar o retrasar una tecla para clavarla, para que esté bien y para que valga, y desde cuándo se enciende la que viene. */
	private static final int CLAVADA = 55, BIEN = 110, VALE = 210, AVISA = 650;
	/** En milésimas: si una nota empieza tan poco después de la que hay que pulsar, suena sola; lo que tiene que faltarle para eso si se ha pulsado tarde, y lo que cede ante la que hay que pulsar. */
	private static final int PEGADA = 300, ALCANZA = 70, CEDE = 60;
	/** Ninguna, y una que ya está sonando sola. */
	static final int NINGUNA = -1, YA = -2;

	final Tema tema;
	private final Timbre timbre;
	private final Apuntes apuntes;
	/** Las que han sonado, y las que van detrás de otra: entonces, detrás de cuál. */
	private final boolean[] bien;
	private final int[] detras;
	/** Cuántos semitonos se ha apartado quien toca al pulsar cada una: va en otra octava. Y si tiene que arrastrar a las suyas. */
	private final int[] octava;
	private final boolean[] lleva;
	private Curso curso;
	private float pos;
	private int van;
	private boolean acabada;
	/** Si se toca a tu ritmo, lo que la lleva; si no, null. */
	private final Avance avance;

	/** @param ritmo si se toca a tu ritmo */
	Lectura(Timbre timbre, Tema tema, Apuntes apuntes, boolean ritmo) {
		this.avance = ritmo ? new Avance(timbre, tema, apuntes) : null;
		this.pos = ritmo ? this.avance.pos() : 0;
		this.timbre = timbre;
		this.tema = tema;
		this.apuntes = apuntes;
		int cuantas = tema.cuantas();
		this.bien = new boolean[cuantas];
		this.lleva = new boolean[cuantas];
		this.octava = new int[cuantas];
		this.detras = new int[cuantas];
		for (int i = 0, primera = 0; i < cuantas; i++) {
			primera = tema.empieza(i) - tema.empieza(primera) < PEGADA ? primera : i;
			this.detras[i] = ritmo ? this.avance.cabeza(i) : primera;
		}
		TemaAbierto.de(tema);
	}

	/** Si va detrás de otra y suena sola. */
	boolean sola(int i) {
		return this.detras[i] != i;
	}

	/** Empieza en cuanto el sonido está abierto, y después sigue a lo que se oye. */
	void avanza(float dt) {
		if (this.acabada) {
			return;
		}
		if (this.avance != null) {
			this.avance.avanza(dt);
			this.pos = this.avance.pos();
			this.van = this.avance.van();
			this.acabada = this.avance.acabada();
			return;
		}
		if (this.curso == null) {
			if (TemaAbierto.de(this.tema).audio() != null) {
				this.curso = new Curso(this.timbre, this.tema, this.apuntes);
				Puntuacion.empezar();
			}
			return;
		}
		this.pos = this.curso.avanza(dt);
		while (this.van < this.bien.length && this.pos > this.tema.empieza(this.van) + VALE) {
			if (!this.bien[this.van] && !this.sola(this.van)) {
				Puntuacion.juzgar(Puntuacion.Juicio.FALLADA, 1);
			}
			this.van++;
		}
		this.acabada = this.pos >= this.tema.dura();
	}

	void deja() {
		if (this.avance != null) {
			this.avance.deja();
		}
		if (this.curso != null && !this.acabada) {
			this.curso.deja();
		}
		this.acabada = true;
	}

	/** Se ha pulsado una tecla. @return la nota de la canción que era, NINGUNA, o YA si es una que acaba de sonar sola */
	int pulsa(int n) {
		if (this.avance != null) {
			int i = this.acabada || TemaAbierto.de(this.tema).audio() == null ? NINGUNA : this.avance.golpe(false);
			if (i >= 0) {
				this.bien[i] = true;
				this.van = this.avance.van();
				this.pos = this.avance.pos();
			}
			return i;
		}
		int suya = NINGUNA;
		float menos = Float.MAX_VALUE;
		for (int i = this.van; i < this.bien.length && this.tema.empieza(i) - this.pos < VALE; i++) {
			float falta = Math.abs(this.tema.empieza(i) - this.pos);
			boolean vale = this.sola(i) ? falta < BIEN : !this.bien[i];
			// Entre una que hay que pulsar y otra que suena sola, casi siempre es la primera.
			falta += this.sola(i) ? CEDE : 0;
			if (vale && (this.tema.nota(i) - n) % 12 == 0 && falta < menos) {
				suya = i;
				menos = falta;
			}
		}
		if (suya < 0) {
			return NINGUNA;
		}
		if (this.sola(suya)) {
			boolean ya = this.bien[suya];
			this.bien[suya] = true;
			return ya ? YA : suya;
		}
		this.bien[suya] = true;
		this.octava[suya] = n - this.tema.nota(suya);
		for (int i = suya + 1; i < this.bien.length && this.detras[i] == suya; i++) {
			this.lleva[i] = this.tema.empieza(i) - this.pos > ALCANZA;
		}
		float error = this.lejos(this.tema.empieza(suya));
		Puntuacion.juzgar(error <= CLAVADA ? Puntuacion.Juicio.CLAVADA : error <= BIEN ? Puntuacion.Juicio.BIEN : Puntuacion.Juicio.JUSTA, 1);
		return suya;
	}

	/** La siguiente que tiene que sonar sola ahora, o NINGUNA. @param antes lo que se adelanta, en milésimas */
	int suena(float antes) {
		if (this.avance != null) {
			int i = this.avance.suena();
			if (i >= 0) {
				this.bien[i] = true;
			}
			return i;
		}
		for (int i = Math.max(0, this.van - 2); i < this.bien.length && this.tema.empieza(i) <= this.pos + antes; i++) {
			if (this.lleva[i] && !this.bien[i]) {
				this.bien[i] = true;
				return i;
			}
		}
		return NINGUNA;
	}

	/** La tecla en la que suena una que va sola: en la octava en la que se está tocando. */
	int tecla(int i) {
		return this.tema.nota(i) + this.octava[this.detras[i]];
	}

	/** Cuánto se ha separado de ese momento, en milésimas. Hay quien pulsa al ver llegar la nota y hay quien pulsa al oír la base, que va una pizca por detrás: las dos cosas están bien. */
	private float lejos(float momento) {
		return Math.max(0, Math.max(momento - this.pos, this.curso.oye() - momento));
	}

	/** Si está sonando. */
	boolean anda() {
		return this.avance != null ? this.avance.anda() : this.curso != null && !this.acabada;
	}

	/** Lo que falta para que acabe la nota acertada que suena en esa tecla, en milésimas. */
	int sostiene(int n) {
		if (this.avance != null) {
			return 0;
		}
		for (int i = Math.min(this.van + 3, this.bien.length - 1); i >= 0 && i >= this.van - 4; i--) {
			if (this.bien[i] && (this.tema.nota(i) - n) % 12 == 0) {
				return Math.max(0, Math.round(this.tema.acaba(i) - this.pos));
			}
		}
		return 0;
	}

	/** De 0 a 1, lo cerca que está de tocar esa tecla. */
	float viene(int n) {
		if (this.avance != null) {
			return this.van < this.bien.length && this.tema.nota(this.van) == n ? 1 : 0;
		}
		for (int i = this.van; i < this.bien.length && this.tema.empieza(i) - this.pos < AVISA; i++) {
			if (!this.bien[i] && !this.sola(i) && this.tema.nota(i) == n) {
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

	/** Si el tiempo lo lleva quien toca. */
	boolean aTuRitmo() {
		return this.avance != null;
	}

	/** Lo que dura esa nota, en milésimas, a la velocidad a la que se toca. */
	int dura(int i) {
		return this.avance != null ? this.avance.dura(i) : this.tema.acaba(i) - this.tema.empieza(i);
	}

	String indicacion() {
		if (this.avance != null && !this.acabada) {
			return this.avance.virgen() ? "Pulsa la tecla que quieras: cada vez suena la nota siguiente." : this.avance.anda() ? "" : "Pulsa cualquier tecla para seguir por donde ibas.";
		}
		boolean solas = false;
		for (int i = 0; i < this.detras.length; i++) {
			solas |= this.sola(i);
		}
		return this.acabada ? "Haz clic en su nombre para repetirla, o elige otra." : Puntuacion.tocadas() >= 3 ? ""
			: solas ? "Pulsa cada tecla cuando su nota llegue a ella. Las que no tienen letra suenan solas." : "Pulsa cada tecla cuando su nota llegue a ella.";
	}
}
