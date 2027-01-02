package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import java.util.stream.IntStream;

/**
 * Tocar a tu ritmo: el tiempo lo lleva quien toca, y cada golpe suyo es la nota siguiente. Lo demás va detrás: la base corre a su paso hasta la nota que viene y, si se para, espera.
 * Las notas que van muy pegadas a otra suenan solas detrás de ella.
 */
final class Avance {
	/** En milésimas: si una nota empieza tan poco después de la que se ha tocado, suena sola; y lo que se adelanta, que es lo que tarda en oírse. */
	private static final int PEGADA = 240, TECLA = 12;
	/** Qué parte de lo que hay entre dos notas puede faltar para dar la siguiente, con la mano o con un botón, y cuántas milésimas como mucho. Así no se la come un rebote. */
	private static final float MANO = .6F, BOTON = .78F;
	private static final int ANTES = 450;
	/** Entre cuánto puede ir, y cuánto sigue a quien toca en cada golpe, según lo que haya pasado desde el anterior, en milésimas. Más de PAUSA veces lo escrito no es ir despacio: es pararse. */
	private static final float DEPRISA = .5F, DESPACIO = 2, SIGUE = .5F, PAUSA = 2.2F;
	private static final int ENTERO = 500;
	/** En milésimas: lo que se espera al siguiente golpe antes de dejar la canción donde está. */
	private static final int SE_DEJA = 5000;
	static final int NINGUNA = -1;

	/** La de la canción, o null. */
	private final Base base;
	/** De tres en tres, como en {@link Tema}, y lo que dura todo, en milésimas. */
	private final int[] notas;
	private final int dura;
	/** La que se ha tocado, o -1; la que espera, o cuántas hay; y la próxima que suena sola. */
	private int dada = NINGUNA, van, sola;
	private float pos, tempo = 1;
	private long cuando;
	private boolean anda, acabada;

	Avance(Timbre timbre, Tema tema, Apuntes apuntes) {
		this(new Base(timbre, tema, apuntes), IntStream.range(0, tema.cuantas()).flatMap(i -> IntStream.of(tema.empieza(i), tema.acaba(i) - tema.empieza(i), tema.nota(i))).toArray(), tema.dura());
	}

	/** Sin base. */
	Avance(int[] notas, int dura) {
		this(null, notas, dura);
	}

	private Avance(Base base, int[] notas, int dura) {
		this.base = base;
		this.notas = notas;
		this.dura = dura;
		this.pos = notas[0];
	}

	private int cuantas() {
		return this.notas.length / 3;
	}

	/** La que hay que tocar después de esa. */
	private int siguiente(int i) {
		int k = i + 1;
		while (k < this.cuantas() && this.notas[3 * k] - this.notas[3 * i] < PEGADA) {
			k++;
		}
		return k;
	}

	/** Hasta cuándo va la base si se toca la nota que empieza en ese momento, en milésimas. */
	static int hasta(Tema t, int ms) {
		for (int i = 0; i < t.cuantas(); i++) {
			if (t.empieza(i) - ms >= PEGADA) {
				return t.empieza(i);
			}
		}
		return t.dura();
	}

	/** Con cuál suena esa: ella misma, o la que hay que tocar antes. */
	int cabeza(int i) {
		int primera = 0;
		for (int k = this.siguiente(0); k <= i && k < this.cuantas(); k = this.siguiente(k)) {
			primera = k;
		}
		return primera;
	}

	/** Un golpe. @param mano si lo da la mano al moverse, que rebota, y no un botón @return la nota que tiene que sonar, o NINGUNA si aún es pronto o ya no quedan */
	int golpe(boolean mano) {
		if (this.acabada) {
			this.vuelve();
		}
		if (this.van >= this.cuantas()) {
			return NINGUNA;
		}
		long ahora = Solista.ahora();
		if (this.dada >= 0 && this.anda) {
			float escrito = this.notas[3 * this.van] - this.notas[3 * this.dada], ha = ahora - this.cuando, toca = escrito * this.tempo;
			if (ha < toca - Math.min(toca * (mano ? MANO : BOTON), ANTES)) {
				return NINGUNA;
			}
			if (ha / escrito < PAUSA) {
				this.tempo = Math.clamp(this.tempo + (ha / escrito - this.tempo) * SIGUE * Math.min(1, escrito / ENTERO), DEPRISA, DESPACIO);
			}
		}
		this.dada = this.van;
		this.van = this.siguiente(this.dada);
		this.sola = this.dada + 1;
		this.pos = this.notas[3 * this.dada];
		this.cuando = ahora;
		this.anda = true;
		if (this.base != null) {
			this.base.lleva(this.notas[3 * this.dada], this.tempo);
		}
		return this.dada;
	}

	/** @param dt en segundos */
	void avanza(float dt) {
		if (!this.anda) {
			return;
		}
		long ahora = Solista.ahora();
		boolean quedan = this.van < this.cuantas();
		float hasta = quedan ? this.notas[3 * this.van] : this.dura;
		this.pos = Math.min(hasta, this.pos + dt * 1000 / this.tempo);
		if (quedan ? ahora - this.cuando > (hasta - this.notas[3 * this.dada]) * this.tempo + SE_DEJA : this.pos >= this.dura) {
			this.acabada = !quedan;
			this.deja();
		} else if (this.base != null) {
			this.base.sigue(this.pos);
		}
	}

	/** La siguiente que tiene que sonar sola ahora, o NINGUNA. */
	int suena() {
		return this.anda && this.sola < this.van && this.pos >= this.notas[3 * this.sola] - TECLA ? this.sola++ : NINGUNA;
	}

	/** Lo que dura esa nota a la velocidad de ahora, en milésimas. */
	int dura(int i) {
		return Math.round(this.notas[3 * i + 1] * this.tempo);
	}

	/** Si esa ya ha terminado. */
	boolean acaba(int i) {
		return this.pos >= this.notas[3 * i] + this.notas[3 * i + 1];
	}

	/** La base se va apagando. Con el siguiente golpe sigue por donde iba. */
	void deja() {
		if (this.base != null) {
			this.base.deja();
		}
		this.anda = false;
	}

	/** Al principio otra vez. */
	private void vuelve() {
		this.dada = NINGUNA;
		this.van = this.sola = 0;
		this.pos = this.notas[0];
		this.tempo = 1;
		this.acabada = false;
	}

	/** Por dónde va, en milésimas: al llegar a la nota que toca, espera. */
	float pos() {
		return this.pos;
	}

	/** La que espera, o cuántas hay si ya no queda ninguna. */
	int van() {
		return this.van;
	}

	/** Cuánto más despacio de lo escrito va quien toca: 1 es como está escrito. */
	float tempo() {
		return this.tempo;
	}

	boolean anda() {
		return this.anda;
	}

	/** Si aún no ha dado el primer golpe. */
	boolean virgen() {
		return this.dada < 0;
	}

	boolean acabada() {
		return this.acabada;
	}
}
