package gg.calvos.craft.musica;

import java.util.Arrays;

/**
 * Una bocina de pera de goma. Al apretarla, el aire hace vibrar la lengüeta y suena mientras queda; al soltarla, la pera se llena otra vez y la lengüeta vuelve a sonar un instante, más aguda y con más aire.
 * Las dos cosas están grabadas de una de verdad. Como la mano manda sobre el aire, la nota sube y baja sin escalones.
 */
public final class Bocina implements Instrumento {
	/** La nota a la que se grabó, y entre qué muestras se repite mientras suena: un número entero de vibraciones. */
	private static final float NOTA_GRABADA = 69.22F, VOLUMEN = .42F;
	private static final int DESDE = 1100, VUELTA = 2768, CRUZA = 1000;
	/** Cada cuántas muestras se mira dónde está la mano. */
	private static final int CADA = 64;
	/** Al soltar: lo que tarda en callar, en segundos, y cuánto se oye la pera al llenarse. */
	private static final float CALLA_EN = .016F, LLENA = .5F;

	private final Piano.Notas notas;
	private volatile float nota = 69, fuerza = .7F;
	private volatile boolean aprieta;
	private volatile int veces;
	private int vistas, espera;
	/** Por dónde van las dos grabaciones; -1, si no suenan. */
	private double va = -1, llena = -1;
	private final Desliza desliza = new Desliza(.012F, true);
	private float nivel, hacia, mano = 69, tono = 69, queda = 1;
	private boolean apretaba;
	private volatile boolean callada = true;

	public Bocina(Piano.Notas notas) {
		this.notas = notas;
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA) {
			this.nota = n + dobla;
			this.fuerza = fuerza;
			this.veces += this.aprieta ? 0 : 1;
			this.callada = false;
		}
		this.aprieta = que == NOTA;
	}

	@Override
	public boolean callada() {
		return this.callada;
	}

	private static float lee(short[] x, double i) {
		int j = (int) i;
		if (j < 1 || j + 2 >= x.length) {
			return 0;
		}
		float r = (float) (i - j), c = x[j - 1], d = x[j], e = x[j + 1], f = x[j + 2], u = (e - c) / 2, v = (f - d) / 2, w = d - e;
		return (d + r * (u + r * (-3 * w - 2 * u - v + r * (2 * w + u + v)))) / 32768;
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		Arrays.fill(izq, 0, cuantas, 0);
		short[] moc = this.notas.de(0, false), ic = this.notas.de(1, false);
		if (moc == null || ic == null) {
			Arrays.fill(der, 0, cuantas, 0);
			this.callada = ++this.espera > 200;
			return;
		}
		boolean aprieta = this.aprieta;
		if (this.veces != this.vistas) {
			this.vistas = this.veces;
			this.va = 1;
			this.llena = -1;
			this.queda = 1;
			this.tono = this.mano = this.nota;
			this.desliza.pon(this.nota);
			this.apretaba = true;
		}
		if (!aprieta && this.apretaba) {
			this.apretaba = false;
			this.llena = 1;
		}
		this.hacia = aprieta ? .45F + .55F * this.fuerza : 0;
		float cae = 1 - (float) Math.exp(-1 / ((aprieta ? .004F : CALLA_EN) * HZ));
		for (int i = 0; i < cuantas; i++) {
			if (i % CADA == 0) {
				this.mano = this.desliza.ve(this.nota, CADA / (float) HZ);
			}
			this.tono += (this.mano - this.tono) * .02F;
			this.nivel += (this.hacia - this.nivel) * cae;
			// La pera se va vaciando: baja un poco y empuja menos.
			this.queda += ((aprieta ? .62F : 1) - this.queda) * .000016F;
			double paso = Math.pow(2, (this.tono - NOTA_GRABADA - .8F * (1 - this.queda)) / 12);
			float s = 0;
			if (this.va >= 0) {
				s = lee(moc, this.va);
				double falta = DESDE + VUELTA - this.va;
				if (falta < CRUZA) {
					float k = (float) (1 - falta / CRUZA);
					s = s * (float) Math.cos(k * Math.PI / 2) + lee(moc, this.va - VUELTA) * (float) Math.sin(k * Math.PI / 2);
				}
				s *= this.nivel * this.queda;
				this.va += paso;
				if (this.va >= DESDE + VUELTA) {
					this.va -= VUELTA;
				}
				if (this.nivel < 1e-3F && !aprieta) {
					this.va = -1;
				}
			}
			if (this.llena >= 0) {
				s += lee(ic, this.llena) * LLENA * (.6F + .4F * this.fuerza);
				this.llena += paso;
				if (this.llena > ic.length - 4) {
					this.llena = -1;
				}
			}
			izq[i] = s * VOLUMEN;
		}
		System.arraycopy(izq, 0, der, 0, cuantas);
		this.callada = !aprieta && this.va < 0 && this.llena < 0;
	}
}
