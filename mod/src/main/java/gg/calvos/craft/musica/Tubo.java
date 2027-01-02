package gg.calvos.craft.musica;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Un tubo de la gaita: lee sus grabaciones, da la vuelta al llegar al final y pasa de una a otra sin cortes, porque por una gaita siempre pasa el aire. */
final class Tubo {
	/** Muestras entre dos decisiones: 0,7 ms. */
	static final int PASO = 32;
	static final float DT = PASO / (float) Instrumento.HZ;
	/** En muestras: desde dónde está ya firme una nota, lo que dura el empalme al dar la vuelta en ella y lo que se mira para que las dos ondas coincidan. */
	private static final int FIRME = 5500, EMPALME = 3600, MIRA = 440;
	/** Entre cuántos sitios se elige al dar la vuelta. */
	private static final int PRUEBA = 5;

	/** Una grabación que suena. */
	private final class Toma {
		final short[] x;
		final int nota;
		/** Por dónde va, por dónde iba antes de dar la vuelta, y cuánto avanza en cada muestra. */
		double lee, leia, paso, dPaso;
		/** Lo que lleva de la vuelta, de 0 a 1; lo que pesa y lo que eso cambia en cada muestra; lo que se sube, para que el empalme no se note, y lo que se subía antes. */
		float cruce = 1, peso, cambia, gana = 1, ganaba = 1;
		/** Si ya se va, la altura a la que se queda. */
		float suya = Float.NaN;

		Toma(short[] x, int nota) {
			this.x = x;
			this.nota = nota;
		}

		/** La onda en ese punto, entre dos muestras. */
		float en(double donde) {
			int i = (int) donde;
			if (i < 1 || i + 2 >= this.x.length) {
				return 0;
			}
			float f = (float) (donde - i), a = this.x[i - 1], b = this.x[i], c = this.x[i + 1], d = this.x[i + 2];
			return b + .5F * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)));
		}

		/** Busca por dónde entrar para que esta onda vaya a la vez que la otra. @return el sitio, lo que se parecen, hasta 1, y lo que hay que subirla para que suene igual */
		double[] encaja(Toma otra, double adonde, double suyo) {
			float vuelta = (float) (Instrumento.HZ / (440 * Math.pow(2, (this.nota - 69) / 12.0))), mejor = -Float.MAX_VALUE;
			double[] sale = {adonde, 0, 1};
			int mira = Math.max(MIRA, (int) (1.6F * vuelta));
			for (float d = 0; d < vuelta; d += 1.5F) {
				float ab = 0, aa = 1, bb = 1;
				for (int k = 0; k < mira; k += 3) {
					float a = otra.en(otra.lee + k * otra.paso), b = this.en(adonde + d + k * suyo);
					ab += a * b;
					aa += a * a;
					bb += b * b;
				}
				float c = ab / (float) Math.sqrt((double) aa * bb);
				if (c > mejor) {
					mejor = c;
					sale[0] = adonde + d;
					sale[1] = c;
					sale[2] = Math.sqrt(aa / bb);
				}
			}
			return sale;
		}

		/** Un sitio cualquiera de lo que ya suena firme. */
		double cualquiera() {
			return FIRME + Tubo.this.azar.nextFloat() * Math.max(0, this.x.length - FIRME - 4 * EMPALME);
		}

		/** Se acaba la grabación: vuelve a un sitio de más atrás. De unos cuantos al azar, el que más se parece a lo que está sonando. */
		private void volver() {
			double[] mejor = null;
			double suyo = -9;
			for (int i = 0; i < PRUEBA; i++) {
				double[] e = this.encaja(this, this.cualquiera(), this.paso);
				double vale = e[1] - .5 * Math.abs(Math.log(e[2]));
				if (vale > suyo) {
					suyo = vale;
					mejor = e;
				}
			}
			this.leia = this.lee;
			this.ganaba = this.gana;
			this.lee = mejor[0];
			this.gana = Math.clamp(this.gana * (float) mejor[2], .6F, 1.6F);
			this.cruce = 0;
		}

		void prepara(float altura) {
			double va = Math.pow(2, ((Float.isNaN(this.suya) ? altura : this.suya) - this.nota) / 12);
			this.paso = this.paso == 0 ? va : this.paso;
			this.dPaso = (va - this.paso) / PASO;
			this.gana += (1 - this.gana) * .0015F;
			if (this.cruce >= 1 && this.lee + (EMPALME + 2 * PASO) * this.paso + 4 > this.x.length) {
				this.volver();
			}
		}

		float muestra() {
			float s = this.en(this.lee) * this.gana;
			this.paso += this.dPaso;
			this.lee += this.paso;
			if (this.cruce < 1) {
				float w = this.cruce * this.cruce * (3 - 2 * this.cruce);
				s = s * w + this.en(this.leia) * this.ganaba * (1 - w);
				this.leia += this.paso;
				this.cruce += 1F / EMPALME;
			}
			this.peso = Math.clamp(this.peso + this.cambia, 0, 1);
			return s * this.peso * this.peso * (3 - 2 * this.peso);
		}
	}

	private final Random azar;
	private final List<Toma> tomas = new ArrayList<>(5);
	private Toma actual;
	private float altura;

	Tubo(Random azar) {
		this.azar = azar;
	}

	/** Lo que suena se va en ese rato, en segundos, a la altura que tenía. */
	void aparta(float en) {
		for (Toma t : this.tomas) {
			t.cambia = -1 / (en * Instrumento.HZ);
			t.suya = Float.isNaN(t.suya) ? this.altura : t.suya;
		}
		this.actual = null;
	}

	/** Empieza a sonar. @param x la grabación, con su nota; @param desde por dónde se entra: 0, desde que la caña arranca; @param en lo que tarda en aparecer, en segundos */
	void arranca(short[] x, int nota, int desde, float en) {
		this.aparta(.006F);
		Toma t = new Toma(x, nota);
		t.lee = desde + 1;
		t.cambia = 1 / (en * Instrumento.HZ);
		this.tomas.add(t);
		this.actual = t;
	}

	/** Sigue sonando, pero en otra nota: los dedos abren o cierran un agujero. @param en lo que dura el paso, en segundos */
	void sigue(short[] x, int nota, float en) {
		Toma antes = this.actual, t = new Toma(x, nota);
		if (antes == null) {
			this.arranca(x, nota, FIRME, en);
			return;
		}
		t.lee = t.encaja(antes, t.cualquiera(), Math.pow(2, (this.altura - nota) / 12))[0];
		this.aparta(en);
		t.cambia = 1 / (en * Instrumento.HZ);
		this.tomas.add(t);
		this.actual = t;
	}

	/** Hacia dónde va la altura en las próximas {@link #PASO} muestras. */
	void prepara(float altura) {
		this.altura = altura;
		this.tomas.removeIf(t -> t.peso <= 0 && t.cambia < 0);
		for (int i = 0; i < this.tomas.size(); i++) {
			this.tomas.get(i).prepara(altura);
		}
	}

	boolean suena() {
		return !this.tomas.isEmpty();
	}

	float muestra() {
		float s = 0;
		for (int i = 0; i < this.tomas.size(); i++) {
			s += this.tomas.get(i).muestra();
		}
		return s / 32768;
	}
}
