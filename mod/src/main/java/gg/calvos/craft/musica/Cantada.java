package gg.calvos.craft.musica;

import java.util.Random;

/**
 * La parte grabada de un músico, nota a nota: se oye solo mientras se toca. Va siempre por donde va la canción, y la mano la dobla hasta su altura, sin escalones: si está en la nota,
 * suena la grabación tal cual. Si se entra un poco antes o un poco después, la nota empieza por su ataque y alcanza a la canción mientras se sostiene, sin que se note.
 * Si en ese momento no hay ninguna, se sostiene la más parecida.
 */
final class Cantada {
	/** Una nota de la grabación, en muestras: dónde empieza y dónde acaba, cuál es, entre dónde y dónde se sostiene sin cambiar, y cuándo se pasa a ella deslizándose desde la anterior, o -1. */
	record Nota(int ini, int fin, int nota, int firme, int suelta, int cruza) {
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
	/** Al deslizarse a una que la grabación ataca de nuevo: cuánto antes empieza a apagarse la anterior, y lo que vuelve atrás para seguir sosteniéndola. */
	private static final int APAGA = 4850, VUELVE = 2650;
	/** Lo que tarda en aparecer y en callarse, lo que tarda en cambiar de altura y cuánto eco queda al soltar. */
	private static final float SALE = .012F, CALLA = .00028F, DESLIZA = .004F, ECO = .34F;
	/** En semitonos: por debajo, la mano está en la nota; por encima, demasiado lejos para doblarla; y lo cerca que hay que estar de la que viene para empezarla ya. */
	private static final float AFINADA = .02F, LEJOS = 7.5F, JUNTO = 1.5F;
	/** Cuando se acaba el aire: la fuerza por debajo de la que ya se nota, y lo que baja hasta que no sostiene la nota, en decibelios. Y de decibelios a logaritmo natural. */
	private static final float FALTA = .24F, CEDE = 6, DB = .1151293F;

	private final short[] x;
	private final Nota[] notas;
	/** Cuántas muestras hay en cada momento, una o dos, y cuántos momentos. */
	private final int canales, largo;
	private final Sala sala = new Sala();
	/** Por dónde va leyendo la grabación y a qué velocidad, y por dónde iba antes, mientras se empalma. */
	private double lee, leia;
	private float va = 1, iba = 1;
	/** Lo que lleva hecho del empalme, de 0 a 1, y lo que avanza en cada muestra; con 0, ninguno. */
	private float cruce = 1, cruza;
	private boolean suena, libre;
	/** La nota de la grabación que está sonando. */
	private int de;
	/** Dónde está la mano, y la altura de lo que suena, que va hacia ella. */
	private float pide, altura, sopla = 1, fuerza = 1, sube, mojada;
	private final Desliza desliza = new Desliza(.004F, true);
	private final Ahogo ahogo = new Ahogo(new Random());
	/** Lo que pierde porque se acaba el aire, de 1 a 0, y cuánto brillo le queda. */
	private float aire = 1, brillo = 1, izq, der;

	/** @param x si son dos canales, alternas */
	Cantada(short[] x, int canales, Nota... notas) {
		this.x = x;
		this.notas = notas;
		this.canales = canales;
		this.largo = x.length / canales;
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
		this.sopla = fuerza;
		this.fuerza = .62F + .62F * fuerza;
		if (!this.suena && this.notas.length > 0) {
			this.suena = true;
			this.altura = altura;
			this.desliza.pon(altura);
			int i = this.buena(pos);
			this.libre = i < 0;
			this.de = this.libre ? this.parecida(pos) : i;
			this.salta(this.notas[this.de].ini - PRE, false);
		}
	}

	void calla() {
		if (this.suena) {
			this.ahogo.corta();
		}
		this.suena = false;
	}

	boolean callada() {
		return !this.suena && this.sube < 1e-4F && this.sala.callada() && !this.ahogo.jadea();
	}

	/** Sin soltar, de una nota a otra que la grabación ataca de nuevo: la primera se sostiene hasta que se cruzan, y la segunda entra ya sonando, sin su ataque. @return si está en ello */
	private boolean liga(int pos, int cuantas) {
		int otra = this.de + 1;
		if (this.libre || otra >= this.notas.length || this.notas[otra].cruza < 0 || pos < this.notas[otra].ini - APAGA || pos >= this.notas[otra].ini) {
			return false;
		}
		Nota n = this.notas[otra];
		if (pos + cuantas / 2 >= n.cruza) {
			this.de = otra;
			this.salta(n.firme, true, this.dobla());
		} else if (this.lee >= n.ini - APAGA) {
			this.salta((int) this.lee - VUELVE, true);
		}
		return true;
	}

	/** Cuánto hay que acelerar la grabación para que suene donde está la mano. */
	private float dobla() {
		float semitonos = this.altura - this.notas[this.de].nota - (this.suena ? this.ahogo.semitonos() : 0);
		return Math.abs(semitonos) < AFINADA ? 1 : (float) Math.pow(2, semitonos / 12);
	}

	private float centro(int i) {
		return i < 0 || i >= this.largo ? 0 : this.canales == 1 ? 2 * this.x[i] : this.x[2 * i] + this.x[2 * i + 1];
	}

	/** Lleva la grabación a otro sitio. @param sigue si es la misma nota, que no se corta: entonces busca por dónde las dos ondas coinciden */
	private void salta(int adonde, boolean sigue) {
		this.salta(adonde, sigue, sigue ? this.va : this.dobla());
	}

	/** @param nueva a qué velocidad se lee allí: si se ha pasado a otra nota, la que la deja a la misma altura */
	private void salta(int adonde, boolean sigue, float nueva) {
		int desde = (int) this.lee, mejor = adonde;
		if (sigue) {
			float paso = nueva / this.va;
			int vuelta = Math.clamp(Math.round(1.1F * Instrumento.HZ / (440 * (float) Math.pow(2, (this.notas[this.de].nota - 69) / 12F))), 60, 640);
			float suyo = -2;
			for (int d = -vuelta; d <= vuelta; d += 2) {
				float ab = 0, aa = 1, bb = 1;
				for (int k = 0; k < MIRA; k += 4) {
					float a = this.centro(desde + k), b = this.centro(adonde + d + Math.round(k * paso));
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
		this.va = nueva;
		this.lee = Math.max(0, mejor);
		if (this.sube < 1e-3F) {
			this.cruce = 1;
			this.cruza = 0;
		} else {
			this.cruce = 0;
			this.cruza = (sigue ? 1 : 1.4F) / EMPALME;
		}
	}

	private void canta(int pos, int cuantas) {
		if (this.liga(pos, cuantas)) {
			return;
		}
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
		int k = this.canales, j = k * i + (k - 1) * oido;
		float f = (float) (donde - i), b = this.x[j];
		if (f == 0) {
			return b;
		}
		float a = this.x[j - k], c = this.x[j + k], d = this.x[j + 2 * k];
		return b + .5F * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)));
	}

	/** Suma lo suyo a lo que ya hay. @param pos por dónde va la canción al empezar este trozo */
	void genera(float[] izq, float[] der, int cuantas, int pos, float volumen) {
		if (this.callada()) {
			return;
		}
		this.altura = this.desliza.ve(this.pide, cuantas / (float) Instrumento.HZ);
		if (this.suena) {
			this.ahogo.sopla(this.sopla, cuantas / (float) Instrumento.HZ);
			this.aire = (float) Math.exp(-DB * (CEDE * Math.clamp((FALTA - this.sopla) / (FALTA - Ahogo.FLOJO), 0, 1) + this.ahogo.decibelios()));
			this.brillo = 1 - .78F * this.ahogo.cuanto();
		}
		if (this.suena && this.cruza == 0) {
			this.canta(pos, cuantas);
		}
		float altura = this.dobla(), moja = this.suena ? this.libre ? .1F : 0 : ECO, k = volumen / 32768;
		for (int i = 0; i < cuantas; i++) {
			if (this.va != altura) {
				this.va += (altura - this.va) * DESLIZA;
				if (Math.abs(altura - this.va) < .0006F) {
					this.va = altura;
					this.lee = altura == 1 ? Math.rint(this.lee) : this.lee;
				}
			}
			this.sube += ((this.suena ? this.fuerza * this.aire : 0) - this.sube) * (this.suena ? SALE : CALLA);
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
			l = this.izq += (l - this.izq) * this.brillo;
			r = this.der += (r - this.der) * this.brillo;
			l *= k * this.sube;
			r *= k * this.sube;
			float jadeo = this.ahogo.bocanada();
			izq[i] += l + this.sala.oido(0) * this.mojada + jadeo;
			der[i] += r + this.sala.oido(1) * this.mojada + jadeo;
			this.sala.pasa((l + r) / 2);
		}
	}
}
