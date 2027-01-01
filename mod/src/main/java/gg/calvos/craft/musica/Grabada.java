package gg.calvos.craft.musica;

/**
 * La parte grabada de un músico, nota a nota: se oye solo mientras se toca. Va siempre por donde va la canción, y la mano la dobla hasta su altura, sin escalones: si está en la nota,
 * suena la grabación tal cual. Si se entra un poco antes o un poco después, la nota empieza por su ataque y alcanza a la canción mientras se sostiene, sin que se note.
 * Si en ese momento no hay ninguna, se sostiene la más parecida.
 * Cuando lleva el ritmo, como una guitarra que rasguea, va siempre a la vez que la canción: el clic solo la deja oír, y otro acorde suena con el mismo compás.
 */
final class Grabada {
	/** Una nota de la grabación, en muestras: dónde empieza y dónde acaba, cuál es, y entre dónde y dónde se sostiene sin cambiar. */
	record Nota(int ini, int fin, int nota, int firme, int suelta) {
		boolean sostiene(int donde) {
			return donde >= this.firme && donde < this.suelta;
		}
	}

	/** En muestras: lo que se deja antes del ataque, cuánto antes se puede entrar y lo que ya no merece la pena empezar de una nota. */
	private static final int PRE = 200, ANTES = 9700, TARDE = 2600;
	/** Lo que se puede ir la grabación de su sitio sin que se note, lo que se mira para empalmar y lo que dura un empalme. */
	private static final int CERCA = 420, MIRA = 480, EMPALME = 440;
	/** Lo mismo mientras la mano la dobla, que va más deprisa o más despacio que la canción. */
	private static final int DOBLADA = 3000;
	/** Lo que tarda en aparecer y en callarse, lo que tarda en cambiar de altura y cuánto eco queda al soltar. */
	private static final float SALE = .012F, CALLA = .00028F, CORTA = .0008F, DESLIZA = .004F, ECO = .34F;
	/** En semitonos: por debajo, la mano está en la nota; por encima, demasiado lejos para doblarla; y lo cerca que hay que estar de la que viene para empezarla ya. */
	private static final float AFINADA = .02F, LEJOS = 7.5F, JUNTO = 1.5F;

	/** Estéreo, alternas. */
	private final short[] x;
	private final boolean ritmo;
	private final Nota[] notas;
	private final int largo;
	private final Sala sala = new Sala();
	/** Por dónde va leyendo la grabación y a qué velocidad, y por dónde iba antes, mientras se empalma. */
	private double lee, leia;
	private float va = 1, iba = 1;
	/** Lo que lleva hecho del empalme, de 0 a 1, y lo que avanza en cada muestra; con 0, ninguno. */
	private float cruce = 1, cruza;
	private boolean suena, libre;
	/** Lleva el ritmo y ha entrado antes de tiempo: espera callada. */
	private boolean espera;
	/** La nota de la grabación que está sonando. */
	private int de;
	/** Dónde está la mano, y la altura de lo que suena, que va hacia ella. */
	private float pide, altura, fuerza = 1, sube, mojada;
	private final Desliza desliza = new Desliza(.004F, true);

	Grabada(short[] x, boolean ritmo, Nota... notas) {
		this.x = x;
		this.ritmo = ritmo;
		this.notas = notas;
		this.largo = x.length / 2;
	}

	/** La última que ha empezado en ese momento de la canción, o -1. */
	private int en(int pos) {
		int i = -1;
		while (i + 1 < this.notas.length && this.notas[i + 1].ini <= pos) {
			i++;
		}
		return i;
	}

	/** A cuántos semitonos está la mano de esa nota. */
	private float lejos(int i) {
		return Math.abs(this.altura - this.notas[i].nota);
	}

	/** La de la canción que se quiere tocar: la que toca ahora o la que viene enseguida. Si no es momento de ninguna, -1. */
	private int buena(int pos) {
		int i = this.en(pos);
		boolean esta = i >= 0 && pos < this.notas[i].fin - TARDE && this.lejos(i) < LEJOS;
		if (i + 1 < this.notas.length && this.notas[i + 1].ini - pos < ANTES && this.lejos(i + 1) < JUNTO && !(esta && this.lejos(i) < this.lejos(i + 1))) {
			return i + 1;
		}
		return esta ? i : -1;
	}

	/** La más parecida que se sostiene bastante, mejor si está cerca. */
	private int parecida(int pos) {
		int mejor = 0;
		float suyo = Float.MAX_VALUE;
		for (int i = 0; i < this.notas.length; i++) {
			Nota t = this.notas[i];
			float d = this.lejos(i) * 3 + Math.abs(t.ini - pos) / (20F * Instrumento.HZ) + Math.max(0, 18000 - (t.suelta - t.firme)) / 2500F;
			if (d < suyo) {
				suyo = d;
				mejor = i;
			}
		}
		return mejor;
	}

	void toca(float altura, float fuerza, int pos) {
		this.pide = altura;
		this.fuerza = .62F + .62F * fuerza;
		if (this.ritmo) {
			this.altura = altura;
		}
		if (!this.suena && this.notas.length > 0) {
			this.suena = true;
			this.altura = altura;
			this.desliza.pon(altura);
			if (this.ritmo) {
				this.de = -1;
				this.libre = false;
				return;
			}
			int i = this.buena(pos);
			this.libre = i < 0;
			this.de = this.libre ? this.parecida(pos) : i;
			this.salta(this.notas[this.de].ini - PRE, false);
		}
	}

	void calla() {
		this.suena = false;
	}

	boolean callada() {
		return !this.suena && this.sube < 1e-4F && this.sala.callada();
	}

	/** Cuánto hay que acelerar la grabación para que suene donde está la mano. */
	private float dobla() {
		float semitonos = this.de < 0 || this.ritmo && !this.libre ? 0 : this.altura - this.notas[this.de].nota;
		return Math.abs(semitonos) < AFINADA ? 1 : (float) Math.pow(2, semitonos / 12);
	}

	private float centro(int i) {
		return i < 0 || i >= this.largo ? 0 : this.x[2 * i] + this.x[2 * i + 1];
	}

	/** Lleva la grabación a otro sitio. @param sigue si es la misma nota, que no se corta: entonces busca por dónde las dos ondas coinciden */
	private void salta(int adonde, boolean sigue) {
		int desde = (int) this.lee, mejor = adonde;
		if (sigue) {
			int vuelta = Math.clamp(Math.round(1.1F * Instrumento.HZ / (440 * (float) Math.pow(2, (this.notas[this.de].nota - 69) / 12F))), 60, 640);
			float suyo = -2;
			for (int d = -vuelta; d <= vuelta; d += 2) {
				float ab = 0, aa = 1, bb = 1;
				for (int k = 0; k < MIRA; k += 4) {
					float a = this.centro(desde + k), b = this.centro(adonde + d + k);
					ab += a * b;
					aa += a * a;
					bb += b * b;
				}
				float c = ab / (float) Math.sqrt((double) aa * bb) - .05F * Math.abs(d) / vuelta;
				if (c > suyo) {
					suyo = c;
					mejor = adonde + d;
				}
			}
		}
		this.leia = this.lee;
		this.iba = this.va;
		this.lee = Math.max(0, mejor);
		if (!sigue) {
			this.va = this.dobla();
		}
		if (this.sube < 1e-3F) {
			this.cruce = 1;
			this.cruza = 0;
		} else {
			this.cruce = 0;
			this.cruza = (sigue ? 1 : 1.4F) / EMPALME;
		}
	}

	/** La que lleva el ritmo: por donde va la canción o, si es otro acorde, por el mismo sitio del compás en que suena. */
	private void acompana(int pos, int cuantas) {
		int i = this.en(pos + cuantas + PRE), sitio = pos;
		boolean esta = i >= 0 && this.lejos(i) < .5F && pos < this.notas[i].fin;
		boolean viene = i + 1 < this.notas.length && this.lejos(i + 1) < .5F && this.notas[i + 1].ini - pos < ANTES;
		if (esta || viene) {
			// Si ya sonaba, sigue hasta que llegue la otra; si acaba de entrar, la espera.
			this.espera = !esta && (this.espera || this.de < 0 || this.libre);
			this.libre = false;
			this.de = Math.max(0, esta ? i : i + 1);
		} else {
			int cual = this.libre && this.lejos(this.de) < .5F ? this.de : this.parecida(pos);
			Nota n = this.notas[cual];
			this.espera = false;
			this.libre = true;
			this.de = cual;
			sitio = n.ini + Math.floorMod(pos - this.notas[Math.max(0, i)].ini, Math.max(1, n.fin - n.ini));
		}
		if (Math.abs((int) this.lee - sitio) > CERCA) {
			this.salta(sitio, false);
		}
	}

	/** La que canta. */
	private void canta(int pos, int cuantas) {
		int lee = (int) this.lee, i = this.en(pos + cuantas + PRE);
		Nota suya = this.notas[this.de];
		if (!this.libre && this.lejos(Math.max(i, this.de)) < LEJOS) {
			if (i > this.de) {
				// La canción ha pasado a la siguiente: la grabación también, aunque la mano aún vaya de camino.
				this.de = i;
				if (Math.abs(lee - pos) > CERCA) {
					this.salta(this.notas[i].ini - PRE, false);
				}
			} else if (Math.abs(lee - pos) > (this.va == 1 ? CERCA : DOBLADA)) {
				// Ha entrado antes o después: se pone en su sitio en cuanto las dos van por lo sostenido.
				if (suya.sostiene(pos) && suya.sostiene(lee)) {
					this.salta(pos, true);
				} else if (lee >= suya.suelta && pos < suya.firme && suya.suelta - suya.firme > 2 * MIRA) {
					this.salta(suya.firme, true);
				}
			}
			return;
		}
		this.libre = true;
		int bien = this.buena(pos);
		if (bien >= 0 && pos + cuantas + PRE >= this.notas[bien].ini) {
			Nota n = this.notas[bien];
			boolean empieza = pos < n.ini + 1800;
			this.libre = false;
			this.de = bien;
			this.salta(empieza ? pos : Math.max(pos, n.firme), false);
			return;
		}
		if (this.lejos(this.de) > 5 || suya.suelta - suya.firme < 3000) {
			int p = this.parecida(pos);
			if (p != this.de) {
				this.de = p;
				this.salta(this.notas[p].firme, false);
				return;
			}
		}
		// Da vueltas en lo sostenido.
		if (lee + 2 * cuantas > suya.suelta || lee < suya.ini - 2 * PRE) {
			this.salta(suya.firme + (int) (Math.max(0, suya.suelta - suya.firme - 6000) * .35 * Math.random()), true);
		}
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
		if (!this.ritmo) {
			this.altura = this.desliza.ve(this.pide, cuantas / (float) Instrumento.HZ);
		}
		if (this.suena && this.cruza == 0) {
			if (this.ritmo) {
				this.acompana(pos, cuantas);
			} else {
				this.canta(pos, cuantas);
			}
		}
		boolean suena = this.suena && !this.espera;
		float altura = this.dobla(), moja = this.ritmo ? .06F : suena ? this.libre ? .1F : 0 : ECO, k = volumen / 32768, calla = this.ritmo ? CORTA : CALLA;
		for (int i = 0; i < cuantas; i++) {
			if (this.va != altura) {
				this.va += (altura - this.va) * DESLIZA;
				if (Math.abs(altura - this.va) < .0006F) {
					this.va = altura;
					this.lee = altura == 1 ? Math.rint(this.lee) : this.lee;
				}
			}
			this.sube += ((suena ? this.fuerza : 0) - this.sube) * (suena ? SALE : calla);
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
			this.mojada += (moja - this.mojada) * .0008F;
			l *= k * this.sube;
			r *= k * this.sube;
			izq[i] += l + this.sala.oido(0) * this.mojada;
			der[i] += r + this.sala.oido(1) * this.mojada;
			this.sala.pasa((l + r) / 2);
		}
	}
}
