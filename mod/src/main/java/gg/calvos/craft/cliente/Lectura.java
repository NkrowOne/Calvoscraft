package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import java.util.stream.IntStream;

/**
 * Tocar una canción con su base en un instrumento de teclas ({@link TecladoMusical}). Las notas caen sin esperar a nadie, y una está acertada si su tecla se pulsa
 * más o menos a tiempo. En cualquier octava vale, y suena hasta donde dura aunque se suelte antes: está pensado para quien no ha tocado nunca.
 * Por eso, las notas que van muy pegadas a otra suenan solas detrás de ella. Quien quiera, también puede pulsarlas.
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
	/** Entre qué notas va. */
	private final int grave, aguda;
	private Curso curso;
	private float pos;
	private int van, desde;
	private boolean acabada;

	Lectura(Timbre timbre, Tema tema, Apuntes apuntes) {
		this.timbre = timbre;
		this.tema = tema;
		this.apuntes = apuntes;
		int cuantas = tema.cuantas();
		this.bien = new boolean[cuantas];
		this.lleva = new boolean[cuantas];
		this.octava = new int[cuantas];
		this.detras = new int[cuantas];
		this.grave = IntStream.range(0, cuantas).map(tema::nota).min().orElse(0);
		this.aguda = IntStream.range(0, cuantas).map(tema::nota).max().orElse(0);
		for (int i = 0, primera = 0; i < cuantas; i++) {
			primera = tema.empieza(i) - tema.empieza(primera) < PEGADA ? primera : i;
			this.detras[i] = primera;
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
		if (this.curso == null) {
			if (TemaAbierto.de(this.tema).audio() != null) {
				this.curso = new Curso(this.timbre, this.tema, this.apuntes);
				Puntuacion.empezar();
				// Las que no le da tiempo a tocar o, si se acaba de unir a otros, las de antes, no son suyas.
				this.desde = Banda.pide(this.tema);
				while (this.van < this.bien.length && this.tema.empieza(this.van) < this.desde) {
					this.van++;
				}
			}
			return;
		}
		this.pos = this.curso.avanza(dt);
		while (this.van < this.bien.length && this.pos > this.tema.empieza(this.van) + VALE) {
			if (!this.bien[this.van] && !this.sola(this.van)) {
				this.juzgar(this.van, Puntuacion.Juicio.FALLADA);
			}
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

	/** Se ha pulsado una tecla. @return la nota de la canción que era, NINGUNA, o YA si es una que acaba de sonar sola */
	int pulsa(int n) {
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
		this.juzgar(suya, error <= CLAVADA ? Puntuacion.Juicio.CLAVADA : error <= BIEN ? Puntuacion.Juicio.BIEN : Puntuacion.Juicio.JUSTA);
		return suya;
	}

	private void juzgar(int i, Puntuacion.Juicio como) {
		Puntuacion.juzgar(como, 1);
		Banda.suena(como != Puntuacion.Juicio.FALLADA);
		float alto = (this.tema.nota(i) - this.grave) / (float) Math.max(1, this.aguda - this.grave);
		Repaso.apunta(this.tema.empieza(i), this.tema.acaba(i) - this.tema.empieza(i), alto, Luces.color(alto), como);
	}

	/** La siguiente que tiene que sonar sola ahora, o NINGUNA. @param antes lo que se adelanta, en milésimas */
	int suena(float antes) {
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
		return this.curso != null && !this.acabada;
	}

	/** Lo que falta para que acabe la nota acertada que suena en esa tecla, en milésimas. */
	int sostiene(int n) {
		for (int i = Math.min(this.van + 3, this.bien.length - 1); i >= 0 && i >= this.van - 4; i--) {
			if (this.bien[i] && (this.tema.nota(i) - n) % 12 == 0) {
				return Math.max(0, Math.round(this.tema.acaba(i) - this.pos));
			}
		}
		return 0;
	}

	/** De 0 a 1, lo cerca que está de tocar esa tecla. */
	float viene(int n) {
		for (int i = this.van; i < this.bien.length && this.tema.empieza(i) - this.pos < AVISA; i++) {
			if (!this.bien[i] && !this.sola(i) && this.tema.nota(i) == n) {
				return Luces.suave(1 - Math.max(0, this.tema.empieza(i) - this.pos) / AVISA);
			}
		}
		return 0;
	}

	/** Si es de las suyas: quien se une a otros empieza a mitad de la canción. */
	boolean suya(int i) {
		return this.tema.empieza(i) >= this.desde;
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
		boolean solas = false;
		for (int i = 0; i < this.detras.length; i++) {
			solas |= this.sola(i);
		}
		return this.acabada ? "Haz clic derecho para repetirla." : Puntuacion.tocadas() >= 3 ? ""
			: solas ? "Pulsa cada tecla cuando su nota llegue a ella. Las que no tienen letra suenan solas." : "Pulsa cada tecla cuando su nota llegue a ella.";
	}
}
