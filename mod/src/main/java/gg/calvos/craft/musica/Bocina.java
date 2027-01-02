package gg.calvos.craft.musica;

import java.util.Arrays;

/**
 * Una bocina de pera de goma. Al apretarla, el aire hace vibrar la lengüeta y suena mientras queda; al soltarla, la pera se llena otra vez y la lengüeta vuelve a sonar un instante, más aguda y con más aire.
 * Las dos cosas están grabadas de una de verdad. Cada nota es otro apretón, aunque no se suelte.
 */
public final class Bocina implements Instrumento {
	/** La nota a la que se grabó, y entre qué muestras se repite mientras suena: un número entero de vibraciones. */
	private static final float NOTA_GRABADA = 69.22F, VOLUMEN = .42F;
	private static final int DESDE = 6712, VUELTA = 58238, CRUZA = 1000;
	/** Lo que queda del apretón anterior en cada muestra: se va en unas milésimas. */
	private static final float SE_VA = .9962F;
	/** Al soltar: lo que tarda en callar, en segundos, y cuánto se oye la pera al llenarse. */
	private static final float CALLA_EN = .016F, LLENA = .5F;

	private final Piano.Notas notas;
	private volatile float nota = 69, fuerza = .7F;
	private volatile boolean aprieta;
	private volatile int veces, tecla;
	private int vistas, espera;
	/** Por dónde van las dos grabaciones; -1, si no suenan. */
	private double va = -1, llena = -1;
	private float nivel, hacia, tono = 69, queda = 1;
	/** El apretón anterior: por dónde iba, lo que avanza en cada muestra y lo que aún se oye. */
	private double iba, avanza = 1;
	private float deja;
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
			this.veces += this.aprieta && n == this.tecla ? 0 : 1;
			this.tecla = n;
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
			if (this.va >= 0) {
				this.iba = this.va;
				this.deja = this.nivel * this.queda;
			}
			this.va = 1;
			this.llena = -1;
			this.queda = 1;
			this.tono = this.nota;
			this.apretaba = true;
		}
		if (!aprieta && this.apretaba) {
			this.apretaba = false;
			this.llena = 1;
		}
		// Cuando a la pera no le queda aire, la lengüeta se para aunque se siga apretando.
		float vacia = Ahogo.con(this.fuerza);
		this.hacia = aprieta ? (.45F + .55F * this.fuerza) * (1 - vacia) : 0;
		float cae = 1 - (float) Math.exp(-1 / ((!aprieta ? CALLA_EN : vacia > 0 ? .03F : .004F) * HZ));
		for (int i = 0; i < cuantas; i++) {
			this.tono += (this.nota - this.tono) * .004F;
			this.nivel += (this.hacia - this.nivel) * cae;
			// La pera se va vaciando: baja un poco y empuja menos.
			this.queda += ((aprieta ? .62F : 1) - this.queda) * .000016F;
			double paso = Math.pow(2, (this.tono - NOTA_GRABADA - .8F * (1 - this.queda)) / 12);
			float s = 0;
			if (this.deja > 1e-3F) {
				s = lee(moc, this.iba) * this.deja;
				this.iba += this.avanza;
				this.deja *= SE_VA;
			}
			if (this.va >= 0) {
				float a = lee(moc, this.va);
				double falta = DESDE + VUELTA - this.va;
				if (falta < CRUZA) {
					float k = (float) (1 - falta / CRUZA);
					a += (lee(moc, this.va - VUELTA) - a) * k;
				}
				s += a * this.nivel * this.queda;
				this.va += paso;
				this.avanza = paso;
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
