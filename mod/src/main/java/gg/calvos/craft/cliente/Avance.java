package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;

/**
 * Avanzar tocando: el tiempo lo lleva quien toca, y cada golpe suyo es la nota siguiente. Lo que acompaña va detrás y, si se para, espera.
 * Las notas que van muy pegadas a otra suenan solas detrás de ella. Las largas, que son las que se marcan, siempre son un golpe.
 */
final class Avance {
	/** En milésimas: si una nota empieza tan poco después de la que se ha tocado, suena sola; y lo que se adelanta, que es lo que tarda en oírse. */
	private static final int PEGADA = 240, TECLA = 12;
	/** Qué parte de lo que hay entre dos notas puede faltar para dar la siguiente con la mano, y cuántas milésimas como mucho: así no se la come un rebote. Si la mano llevaba QUIETA un rato, el golpe es a propósito y puede faltar más. */
	private static final float MANO = .6F, ADREDE = .65F;
	private static final int ANTES = 450, QUIETA = 380;
	/** En milésimas: lo mínimo entre dos clics, que siempre son a propósito; y lo que se guarda un golpe de la mano que llega un poco pronto, para que no se pierda. */
	private static final int CLIC = 60, GUARDA = 80;
	/** En milésimas: lo que puede separar una nota de la siguiente para que se mantenga hasta ella; lo que se mantiene si quien toca se retrasa, con el botón pulsado y sin él; y cuándo empieza a apagarse y hasta dónde. */
	private static final int JUNTO = 80, AGUANTA = 2400, SUELTA = 280, LLENA = 500;
	private static final float APAGADA = .4F;
	/** Entre cuánto puede ir, y cuánto sigue a quien toca en cada golpe, según lo que haya pasado desde el anterior, en milésimas. Más de PAUSA veces lo escrito no es ir despacio: es pararse. */
	private static final float DEPRISA = .5F, DESPACIO = 2, SIGUE = .5F, PAUSA = 2.2F;
	private static final int ENTERO = 300;
	/** En milésimas: lo que se espera al siguiente golpe antes de dejar la canción donde está. */
	private static final int SE_DEJA = 5000;
	static final int NINGUNA = -1;

	/** De tres en tres, como en {@link Tema}, y lo que dura todo, en milésimas. */
	private final int[] notas;
	private final int dura;
	/** Cuáles da quien toca; las demás suenan solas. */
	private final boolean[] suyas;
	/** La que se ha tocado, o -1; la que espera, o cuántas hay; y la próxima que suena sola. */
	private int dada = NINGUNA, van, sola;
	/** Por dónde va, y por dónde iría si no esperase, en milésimas; y cuánto más despacio de lo escrito va quien toca. */
	private float pos, libre, tempo = 1;
	private final Marcha marcha = new Marcha();
	private float seVe;
	/** Cuándo se dio la última, cuándo llegó la mano a un lado por última vez, aunque no contara, y cuándo suena el golpe que se ha guardado, o 0. */
	private long cuando, llego, guardado;
	private boolean anda, acabada;

	Avance(int[] notas, int dura) {
		this.notas = notas;
		this.dura = dura;
		this.suyas = new boolean[notas.length / 3];
		this.suyas[0] = true;
		for (int k = 1, dio = 0; k < this.suyas.length; k++) {
			if (notas[3 * k] - notas[3 * dio] >= PEGADA && !this.estorba(k)) {
				this.suyas[k] = true;
				dio = k;
			}
		}
		this.pos = this.libre = this.seVe = notas[0];
	}

	/** Lo que pasa desde que empieza esa hasta que empieza la siguiente. */
	private int hasta(int i) {
		return (i + 1 < this.cuantas() ? this.notas[3 * i + 3] : Integer.MAX_VALUE) - this.notas[3 * i];
	}

	/** Si, al ser corta, un golpe en ella no dejaría tiempo para dar la larga que viene detrás. */
	private boolean estorba(int i) {
		if (this.hasta(i) < PEGADA) {
			for (int k = i + 1; k < this.cuantas() && this.notas[3 * k] - this.notas[3 * i] < PEGADA; k++) {
				if (this.hasta(k) >= PEGADA) {
					return true;
				}
			}
		}
		return false;
	}

	private int cuantas() {
		return this.notas.length / 3;
	}

	/** La que hay que tocar después de esa. */
	private int siguiente(int i) {
		int k = i + 1;
		while (k < this.cuantas() && !this.suyas[k]) {
			k++;
		}
		return k;
	}

	/** El golpe de la mano que llegó un poco pronto, si ya le toca. @return la nota que tiene que sonar, o NINGUNA */
	int pendiente() {
		if (this.guardado == 0 || Solista.ahora() < this.guardado) {
			return NINGUNA;
		}
		this.guardado = 0;
		return this.anda ? this.golpe(false) : NINGUNA;
	}

	/** Un golpe. @param mano si lo da la mano al moverse, que rebota, y no un botón @return la nota que tiene que sonar, o NINGUNA si aún es pronto o ya no quedan */
	int golpe(boolean mano) {
		if (this.acabada) {
			if (mano) {
				// La mano que aún se mueve no la empieza otra vez: eso lo hace un clic.
				return NINGUNA;
			}
			this.vuelve();
		}
		if (this.van >= this.cuantas()) {
			return NINGUNA;
		}
		long ahora = Solista.ahora();
		if (this.dada >= 0 && this.anda) {
			float escrito = this.notas[3 * this.van] - this.notas[3 * this.dada], ha = ahora - this.cuando, toca = escrito * this.tempo;
			boolean adrede = ahora - this.llego > QUIETA;
			this.llego = mano ? ahora : this.llego;
			float falta = (mano ? toca - (adrede ? toca * ADREDE : Math.min(toca * MANO, ANTES)) : CLIC) - ha;
			if (falta > 0) {
				this.guardado = mano && falta < GUARDA ? ahora + (long) Math.ceil(falta) : this.guardado;
				return NINGUNA;
			}
			// Acortar una nota larga no es ir más deprisa.
			if (ha / escrito < PAUSA && (toca < 2 * ANTES || ha > toca / 2)) {
				this.tempo = Math.clamp(this.tempo + (ha / escrito - this.tempo) * SIGUE * Math.min(1, escrito / ENTERO), DEPRISA, DESPACIO);
			}
		}
		this.llego = mano ? ahora : this.llego;
		this.guardado = 0;
		this.dada = this.van;
		this.van = this.siguiente(this.dada);
		this.sola = this.dada + 1;
		this.pos = this.libre = this.notas[3 * this.dada];
		this.cuando = ahora;
		this.anda = true;
		return this.dada;
	}

	/** @param dt en segundos */
	void avanza(float dt) {
		boolean quedan = this.van < this.cuantas();
		float hasta = quedan ? this.notas[3 * this.van] : this.dura;
		this.libre += this.anda ? dt * 1000 / this.tempo : 0;
		this.seVe = this.marcha.sigue(this.libre, hasta, 1000 / this.tempo, this.anda, dt);
		if (!this.anda) {
			return;
		}
		long ahora = Solista.ahora();
		this.pos = Math.min(hasta, this.libre);
		if (quedan ? ahora - this.cuando > (hasta - this.notas[3 * this.dada]) * this.tempo + SE_DEJA : this.pos >= this.dura) {
			this.acabada = !quedan;
			this.deja();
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

	/** Si esa ya ha terminado. La que va unida a la que espera se mantiene hasta que se toque, para que no haya un hueco si quien toca se retrasa. @param pulsa si sigue con el botón pulsado */
	boolean acaba(int i, boolean pulsa) {
		int fin = this.notas[3 * i] + this.notas[3 * i + 1];
		if (this.pos < fin) {
			return false;
		}
		boolean unida = this.van < this.cuantas() && this.sola >= this.van && this.notas[3 * this.van] - fin <= JUNTO;
		return !unida || this.tarde() > (pulsa ? AGUANTA : SUELTA);
	}

	/** Lo que se retrasa el siguiente golpe, en milésimas; negativo si aún no es su hora. */
	private float tarde() {
		return Solista.ahora() - this.cuando - (this.notas[3 * this.van] - this.notas[3 * this.dada]) * this.tempo;
	}

	/** Con qué parte de su fuerza sigue una nota que se mantiene: al rato se va apagando. */
	float queda() {
		return this.anda && this.van < this.cuantas() ? 1 - (1 - APAGADA) * Math.clamp((this.tarde() - LLENA) / (AGUANTA - LLENA), 0, 1) : 1;
	}

	/** Se para. Con el siguiente golpe sigue por donde iba. */
	void deja() {
		this.guardado = 0;
		this.anda = false;
	}

	/** Al principio otra vez. */
	private void vuelve() {
		this.dada = NINGUNA;
		this.van = this.sola = 0;
		this.pos = this.libre = this.notas[0];
		this.tempo = 1;
		this.acabada = false;
	}

	/** Por dónde va, en milésimas: al llegar a la nota que toca, espera. */
	float pos() {
		return this.pos;
	}

	/** Por dónde va lo que se dibuja, en milésimas ({@link Marcha}). */
	float seVe() {
		return this.seVe;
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
