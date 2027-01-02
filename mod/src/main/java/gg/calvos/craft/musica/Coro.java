package gg.calvos.craft.musica;

import java.util.List;

/**
 * Las partes de una canción que se toca entre varios ({@link Cancion}). Cada una suena de su grabación mientras nadie la lleva. Cuando la lleva otra persona, suena su instrumento con las notas
 * de la partitura, cada una en su momento: así va a compás aunque lo que toca tarde en llegar. Y mientras falla, se calla.
 */
public final class Coro {
	/** Lo que tarda una grabación en callarse o en volver, por muestra, y a partir de cuántas muestras de salto se busca otra vez por dónde va la partitura. */
	private static final float CAMBIA = .0011F;
	private static final int SALTO = 64;
	/** Lo que suena una grabación respecto a la base. Y la de uno mismo, para que se oiga bien. */
	public static final float SUENA = 1, MIA = 1.5F;

	/** Lo que hace un instrumento en un momento. @param muestra desde el principio de la canción; @param que uno de {@link Instrumento}; @param tarda en milésimas: las cuerdas de un rasgueo no suenan a la vez */
	public record Toque(int muestra, byte que, int n, float fuerza, float tarda) {
	}

	/** Alguien que lleva una parte con su instrumento. */
	private static final class Atril {
		private final Instrumento voz;
		private final List<Toque> toques;
		/** Si cada nota se sostiene hasta que se dice otra cosa: entonces, quien vuelve a acertar a mitad de una ya la hace sonar. */
		private final boolean sostiene;
		private final float volumen;
		private int va, espera = -1;
		private boolean antes = true;

		private Atril(Instrumento voz, List<Toque> toques, boolean sostiene, float volumen) {
			this.voz = voz;
			this.toques = toques;
			this.sostiene = sostiene;
			this.volumen = volumen;
		}

		private void genera(float[] izq, float[] der, float[] uno, float[] otro, int cuantas, int p, boolean bien) {
			if (Math.abs(p - this.espera) > SALTO) {
				this.voz.gesto(Instrumento.CALLA, 0, 0, 0);
				this.va = 0;
				while (this.va < this.toques.size() && this.toques.get(this.va).muestra < p) {
					this.va++;
				}
			}
			this.espera = p + cuantas;
			if (bien != this.antes) {
				this.antes = bien;
				if (!bien) {
					this.voz.gesto(Instrumento.CALLA, 0, 0, 0);
				} else if (this.sostiene) {
					for (int i = this.va - 1; i >= 0 && this.toques.get(i).fuerza > 0; i--) {
						this.da(this.toques.get(i));
					}
				}
			}
			for (; this.va < this.toques.size() && this.toques.get(this.va).muestra < p + cuantas; this.va++) {
				if (bien) {
					this.da(this.toques.get(this.va));
				}
			}
			this.voz.genera(uno, otro, cuantas);
			for (int i = 0; i < cuantas; i++) {
				izq[i] += uno[i] * this.volumen;
				der[i] += otro[i] * this.volumen;
			}
		}

		private void da(Toque t) {
			this.voz.gesto(t.que, t.n, t.fuerza, 0, t.tarda);
		}
	}

	private static final class Parte {
		/** Lo que debe sonar su grabación, lo que suena y desde qué muestra: hasta entonces suena entera, aunque ya haya quien la lleve. */
		private volatile float pide = SUENA;
		private float va = SUENA;
		private volatile int desde;
		private volatile Atril atril;
		private volatile boolean bien = true;
	}

	private final Parte[] partes;
	/** Cuál lleva uno mismo con la grabación, o -1. */
	private volatile int mia = -1;
	private float[] uno = new float[0], otro = uno;

	public Coro(int partes) {
		this.partes = new Parte[partes];
		for (int i = 0; i < partes; i++) {
			this.partes[i] = new Parte();
		}
	}

	/** Nadie la lleva: vuelve a sonar su grabación. */
	public void libre(int parte) {
		Parte p = this.partes[parte];
		p.atril = null;
		p.pide = SUENA;
		p.desde = 0;
		if (this.mia == parte) {
			this.mia = -1;
		}
	}

	/** La lleva uno mismo. @param grabada si lo que toca es la grabación, y no su instrumento; @param desde qué muestra */
	public void mia(int parte, boolean grabada, int desde) {
		Parte p = this.partes[parte];
		p.atril = null;
		p.desde = desde;
		p.pide = 0;
		this.mia = grabada ? parte : -1;
	}

	/** La lleva otra persona, y suena su grabación. @param desde qué muestra */
	public void suya(int parte, int desde) {
		this.pon(parte, null, desde);
	}

	/** La lleva otra persona, y suena su instrumento. @param sostiene si cada nota dura hasta que se dice otra cosa; @param volumen el suyo, respecto a la base; @param desde qué muestra */
	public void suya(int parte, Instrumento voz, List<Toque> toques, boolean sostiene, float volumen, int desde) {
		this.pon(parte, new Atril(voz, toques, sostiene, volumen), desde);
	}

	private void pon(int parte, Atril a, int desde) {
		Parte p = this.partes[parte];
		p.desde = desde;
		p.atril = a;
		p.pide = a == null && p.bien ? SUENA : 0;
		if (this.mia == parte) {
			this.mia = -1;
		}
	}

	/** Si quien la lleva está acertando. */
	public void bien(int parte, boolean bien) {
		Parte p = this.partes[parte];
		p.bien = bien;
		Atril a = p.atril;
		if (a == null) {
			p.pide = bien ? SUENA : 0;
		}
	}

	/** Las añade a lo que ya hay. @param pistas una sola muestra para los dos oídos, o null si esa parte no está grabada; @param p por dónde va la canción; @param toca si suena lo que lleva uno mismo; @param volumen el de la base */
	void genera(short[][] pistas, float[] izq, float[] der, int cuantas, int p, boolean toca, float volumen) {
		if (this.uno.length < cuantas) {
			this.uno = new float[cuantas];
			this.otro = new float[cuantas];
		}
		int mia = this.mia;
		for (int k = 0; k < this.partes.length; k++) {
			Parte parte = this.partes[k];
			boolean antes = p < parte.desde;
			short[] x = pistas[k];
			if (x != null) {
				float pide = antes ? SUENA : k == mia ? toca ? MIA : 0 : parte.pide;
				for (int i = 0; i < cuantas; i++) {
					parte.va += (pide - parte.va) * CAMBIA;
					int j = p + i;
					if (j >= 0 && j < x.length && parte.va > 1e-4F) {
						float y = x[j] * parte.va * volumen / 32768;
						izq[i] += y;
						der[i] += y;
					}
				}
			}
			Atril a = parte.atril;
			if (a != null && !antes) {
				a.genera(izq, der, this.uno, this.otro, cuantas, p, parte.bien);
			}
		}
	}
}
