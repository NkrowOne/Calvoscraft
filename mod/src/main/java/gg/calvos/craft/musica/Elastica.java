package gg.calvos.craft.musica;

/**
 * Una grabación que va al paso de quien toca: cada golpe la lleva a su sitio, sigue a esa velocidad hasta donde empieza el siguiente y, si no llega, se va apagando y espera.
 * La velocidad cambia sin cambiar el tono: se toma a trozos, y cada uno se empalma por donde más se parece a como seguía el anterior. Si va a la suya, los trozos son seguidos y suena intacta.
 * Puede llevar dos a la vez, la base y la parte del jugador, cortadas siempre por el mismo sitio.
 */
final class Elastica {
	/** En muestras: lo que avanza cada trozo, que dura el doble; lo que se puede apartar de su sitio para empalmar bien, y cada cuántas se compara. */
	private static final int PASO = 882, BUSCA = 420, SALTA = 6, MIRA = 8;
	/** Lo que tarda en cruzarse lo nuevo con lo que sonaba, y cuánto antes del golpe siguiente se queda esperando. */
	private static final int CRUCE = 300, ANTES = 900;
	/** Por cuánto de lo último da vueltas mientras espera. */
	private static final int ESPERA = 4000;
	/** Lo que tarda en apagarse mientras espera, por muestra; y lo que tarda la parte del jugador en salir y en callar. */
	private static final float SE_APAGA = 1 / (.16F * Instrumento.HZ), SALE = .012F, CALLA = .0012F;
	private static final float[] VENTANA = new float[2 * PASO];

	static {
		for (int i = 0; i < VENTANA.length; i++) {
			VENTANA[i] = (float) (.5 - .5 * Math.cos(Math.PI * (i + .5) / PASO));
		}
	}

	/** Estéreo, alternas. La segunda va siempre con la base; ella y la del jugador pueden ser null. */
	private final short[] base, otra, suya;
	private final float[][] sale = new float[4][PASO], cola = new float[4][PASO], iba = new float[4][CRUCE];
	/** Por dónde va, dónde está el último trozo, cuánto lleva leído de lo preparado y cuánto queda del cruce. */
	private double pos;
	private int trozo, leido = PASO, cruza;
	private float prisa = 1, viva = 1, abre;
	private int hasta;
	private boolean nueva = true;

	Elastica(short[] base, short[] otra, short[] suya) {
		this.base = base;
		this.otra = otra;
		this.suya = suya;
	}

	/** Un golpe. @param desde y hasta, en muestras; @param prisa 1, como está grabada; 2, el doble de deprisa */
	void lleva(int desde, int hasta, float prisa) {
		// Lo que sonaba se va mientras entra lo nuevo.
		for (int i = 0; i < CRUCE; i++) {
			if (this.leido == PASO) {
				this.prepara();
			}
			for (int c = 0; c < 4; c++) {
				this.iba[c][i] = this.sale[c][this.leido] * this.viva * (c < 2 ? 1 : this.abre);
			}
			this.leido++;
		}
		this.cruza = CRUCE;
		this.pos = desde;
		this.hasta = Math.max(desde, hasta - ANTES);
		this.prisa = prisa;
		this.viva = 1;
		this.nueva = true;
		this.leido = PASO;
	}

	/** Por dónde va, en muestras. */
	int pos() {
		return (int) this.pos;
	}

	private float de(short[] x, int i, int oido) {
		i = 2 * i + oido;
		return x == null || i < 0 || i >= x.length ? 0 : x[i] / 32768F;
	}

	/** @param c 0 y 1, los dos oídos de la base; 2 y 3, los de la parte del jugador */
	private float lee(int c, int i) {
		return c < 2 ? this.de(this.base, i, c) + this.de(this.otra, i, c) : this.de(this.suya, i, c - 2);
	}

	/** Lo que se parece lo que empieza en «a» a lo que empieza en «b». */
	private float parecido(int a, int b) {
		float ab = 0, bb = 1e-4F;
		for (int i = 0; i < PASO; i += MIRA) {
			float x = this.de(this.base, a + i, 0) + this.de(this.base, a + i, 1), y = this.de(this.base, b + i, 0) + this.de(this.base, b + i, 1);
			ab += x * y;
			bb += y * y;
		}
		return ab / (float) Math.sqrt(bb);
	}

	/** El siguiente trozo. */
	private void prepara() {
		int sigue = this.trozo + PASO, va = (int) this.pos;
		if (this.pos >= this.hasta && !this.nueva) {
			// Espera dando vueltas por lo último que ha sonado, cada vez por un sitio, para que no zumbe.
			va -= PASO + (int) (Math.random() * ESPERA);
		}
		if (this.nueva) {
			this.trozo = va;
		} else if (Math.abs(sigue - va) <= BUSCA) {
			// Sigue por donde iba: así no se nota nada.
			this.trozo = sigue;
		} else {
			int mejor = va;
			float gana = -Float.MAX_VALUE;
			for (int d = -BUSCA; d <= BUSCA; d += SALTA) {
				float p = this.parecido(sigue, va + d);
				if (p > gana) {
					gana = p;
					mejor = va + d;
				}
			}
			this.trozo = mejor;
		}
		for (int c = 0; c < 4; c++) {
			for (int i = 0; i < PASO && (c < 2 || this.suya != null); i++) {
				float a = this.lee(c, this.trozo + i);
				// El primero entra entero, para que no se pierda su ataque.
				this.sale[c][i] = this.nueva ? a : this.cola[c][i] + a * VENTANA[i];
				this.cola[c][i] = this.lee(c, this.trozo + PASO + i) * VENTANA[PASO + i];
			}
		}
		this.nueva = false;
		this.leido = 0;
		this.pos = Math.min(this.pos + PASO * this.prisa, this.hasta);
	}

	/** Suma lo siguiente. @param suena si el jugador está tocando su parte */
	void genera(float[] izq, float[] der, int cuantas, float fuerte, float suFuerte, boolean suena) {
		for (int i = 0; i < cuantas; i++) {
			if (this.leido == PASO) {
				this.prepara();
			}
			if (this.pos >= this.hasta) {
				this.viva -= this.viva * SE_APAGA;
			}
			this.abre += ((suena ? 1 : 0) - this.abre) * (suena ? SALE : CALLA);
			float k = this.cruza > 0 ? this.cruza / (float) CRUCE : 0, v = this.viva * (1 - k), s = this.abre * v * suFuerte;
			int j = this.leido++, q = CRUCE - this.cruza;
			izq[i] += this.sale[0][j] * v * fuerte + this.sale[2][j] * s;
			der[i] += this.sale[1][j] * v * fuerte + this.sale[3][j] * s;
			if (this.cruza > 0) {
				izq[i] += k * (this.iba[0][q] * fuerte + this.iba[2][q] * suFuerte);
				der[i] += k * (this.iba[1][q] * fuerte + this.iba[3][q] * suFuerte);
				this.cruza--;
			}
		}
	}
}
