package gg.calvos.craft.musica;

/** La parte grabada de una guitarra que rasguea: va siempre a la vez que la canción. Tocar solo la deja oír y, como mucho, la hace vibrar. */
final class Grabada {
	/** En muestras: lo que se puede ir de su sitio sin que se note, y lo mismo mientras vibra, que va más deprisa o más despacio que la canción. */
	private static final int CERCA = 420, VIBRANDO = 3000;
	/** En muestras: hasta dónde se busca por dónde empalmar, lo que se mira para elegirlo y lo que dura un empalme. */
	private static final int BUSCA = 600, MIRA = 480, EMPALME = 440;
	/** Lo que tarda en aparecer, en callarse y en cambiar de altura, por muestra, y cuánto eco lleva. */
	private static final float SALE = .012F, CALLA = .0008F, DESLIZA = .004F, ECO = .06F;
	/** En semitonos: por debajo, la mano está quieta. */
	private static final float QUIETA = .02F;

	/** Estéreo, alternas. */
	private final short[] x;
	private final int largo;
	private final Sala sala = new Sala();
	/** Por dónde va leyendo la grabación y a qué velocidad, y por dónde iba antes, mientras se empalma. */
	private double lee, leia;
	private float va = 1, iba = 1;
	/** Lo que lleva hecho del empalme, de 0 a 1, y lo que avanza en cada muestra; con 0, ninguno. */
	private float cruce = 1, cruza;
	private boolean suena;
	/** Lo que la dobla el vibrato, en semitonos. */
	private float vibra;
	private float fuerza = 1, sube;

	Grabada(short[] x) {
		this.x = x;
		this.largo = x.length / 2;
	}

	/** @param dobla lo que se aparta de su nota, en semitonos */
	void toca(float dobla, float fuerza) {
		this.vibra = dobla;
		this.fuerza = .62F + .62F * fuerza;
		this.suena = true;
	}

	void calla() {
		this.suena = false;
	}

	boolean callada() {
		return !this.suena && this.sube < 1e-4F && this.sala.callada();
	}

	private float centro(int i) {
		return i < 0 || i >= this.largo ? 0 : this.x[2 * i] + this.x[2 * i + 1];
	}

	/** La pone por donde va la canción. Si se está oyendo, busca por dónde coinciden las dos ondas. */
	private void salta(int adonde) {
		boolean oye = this.sube > 1e-3F;
		int desde = (int) this.lee, mejor = adonde;
		if (oye) {
			float suyo = -2;
			for (int d = -BUSCA; d <= BUSCA; d += 2) {
				float ab = 0, aa = 1, bb = 1;
				for (int k = 0; k < MIRA; k += 4) {
					float a = this.centro(desde + k), b = this.centro(adonde + d + k);
					ab += a * b;
					aa += a * a;
					bb += b * b;
				}
				float c = ab / (float) Math.sqrt((double) aa * bb) - .05F * Math.abs(d) / BUSCA;
				if (c > suyo) {
					suyo = c;
					mejor = adonde + d;
				}
			}
		}
		this.leia = this.lee;
		this.iba = this.va;
		this.lee = Math.max(0, mejor);
		this.cruce = oye ? 0 : 1;
		this.cruza = oye ? 1F / EMPALME : 0;
	}

	private float muestra(double donde, int oido) {
		int i = (int) donde;
		if (i < 1 || i + 2 >= this.largo) {
			return 0;
		}
		float f = (float) (donde - i), b = this.x[2 * i + oido];
		if (f == 0) {
			return b;
		}
		float a = this.x[2 * i - 2 + oido], c = this.x[2 * i + 2 + oido], d = this.x[2 * i + 4 + oido];
		return b + .5F * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)));
	}

	/** Suma lo suyo a lo que ya hay. @param pos por dónde va la canción al empezar este trozo */
	void genera(float[] izq, float[] der, int cuantas, int pos, float volumen) {
		if (this.callada()) {
			return;
		}
		if (this.suena && this.cruza == 0 && Math.abs((int) this.lee - pos) > (this.va == 1 ? CERCA : VIBRANDO)) {
			this.salta(pos);
		}
		float altura = Math.abs(this.vibra) < QUIETA ? 1 : (float) Math.pow(2, this.vibra / 12), k = volumen / 32768;
		for (int i = 0; i < cuantas; i++) {
			if (this.va != altura) {
				this.va += (altura - this.va) * DESLIZA;
				if (Math.abs(altura - this.va) < .0006F) {
					this.va = altura;
					this.lee = altura == 1 ? Math.rint(this.lee) : this.lee;
				}
			}
			this.sube += ((this.suena ? this.fuerza : 0) - this.sube) * (this.suena ? SALE : CALLA);
			float l = this.muestra(this.lee, 0), r = this.muestra(this.lee, 1);
			if (this.cruza > 0) {
				float w = this.cruce * this.cruce * (3 - 2 * this.cruce);
				l = l * w + this.muestra(this.leia, 0) * (1 - w);
				r = r * w + this.muestra(this.leia, 1) * (1 - w);
				this.leia += this.iba;
				this.cruce += this.cruza;
				if (this.cruce >= 1) {
					this.cruza = 0;
				}
			}
			this.lee += this.va;
			l *= k * this.sube;
			r *= k * this.sube;
			izq[i] += l + this.sala.oido(0) * ECO;
			der[i] += r + this.sala.oido(1) * ECO;
			this.sala.pasa((l + r) / 2);
		}
	}
}
