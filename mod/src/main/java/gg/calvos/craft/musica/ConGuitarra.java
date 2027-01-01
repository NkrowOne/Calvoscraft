package gg.calvos.craft.musica;

/** La percusión con una guitarra que la acompaña: los gestos de las cuerdas son para ella. */
public final class ConGuitarra implements Instrumento {
	private static final float VOLUMEN = 1.2F;

	private final Instrumento golpes, guitarra;
	private float[] uno = new float[0], otro = uno;

	public ConGuitarra(Instrumento golpes, Instrumento guitarra) {
		this.golpes = golpes;
		this.guitarra = guitarra;
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.gesto(que, n, fuerza, dobla, 0);
	}

	/** Soltar el golpe de abajo es parar solo la percusión. */
	@Override
	public void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
		if (que >= CUERDA || que == CALLA) {
			this.guitarra.gesto(que, n, fuerza, dobla, tarda);
		}
		if (que < CUERDA) {
			this.golpes.gesto(que == SUELTA && n == Percusion.ABAJO ? CALLA : que, n, fuerza, dobla, tarda);
		}
	}

	@Override
	public boolean callada() {
		return this.golpes.callada() && this.guitarra.callada();
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		this.golpes.genera(izq, der, cuantas);
		if (this.guitarra.callada()) {
			return;
		}
		if (this.uno.length < cuantas) {
			this.uno = new float[cuantas];
			this.otro = new float[cuantas];
		}
		this.guitarra.genera(this.uno, this.otro, cuantas);
		for (int i = 0; i < cuantas; i++) {
			izq[i] += this.uno[i] * VOLUMEN;
			der[i] += this.otro[i] * VOLUMEN;
		}
	}
}
