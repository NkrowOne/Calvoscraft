package gg.calvos.craft.musica;

/** Un instrumento que también puede tocar con una canción: mientras suena, la base acompaña y, si su parte está grabada, lo que se toca es esa grabación. */
public final class ConCancion implements Instrumento {
	/** Lo que tarda en bajar el instrumento para no tapar a la base, por muestra. */
	private static final float BAJA = .0003F;

	private final Instrumento solo;
	private final float conBase;
	private volatile Cancion cancion;
	private float[] uno = new float[0], otro = uno;
	private float suyo = 1;

	/** @param conBase lo que suena con una canción, respecto a cuando toca solo */
	public ConCancion(Instrumento solo, float conBase) {
		this.solo = solo;
		this.conBase = conBase;
	}

	/** Empieza con esta. La que hubiera se corta. */
	public void pon(Cancion nueva) {
		this.solo.gesto(CALLA, 0, 0, 0);
		this.cancion = nueva;
	}

	/** La base se va apagando. */
	public void deja() {
		Cancion c = this.cancion;
		if (c != null) {
			c.gesto(CALLA, 0, 0, 0);
			c.dejar();
		}
	}

	/** La corta ya, sin apagarla poco a poco. */
	public void corta() {
		Cancion c = this.cancion;
		if (c != null) {
			c.gesto(CALLA, 0, 0, 0);
			c.cortar();
		}
	}

	/** @return la que suena, o null */
	public Cancion cancion() {
		Cancion c = this.cancion;
		return c != null && c.anda() ? c : null;
	}

	/** Quién da las notas ahora. Lo de las cuerdas sueltas es siempre del instrumento. */
	private Instrumento voz(byte que) {
		Cancion c = que >= CUERDA ? null : this.cancion();
		return c != null && c.grabada() ? c : this.solo;
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		this.gesto(que, n, fuerza, dobla, 0);
	}

	/** Una cuerda sin fuerza solo mueve la mano: lo que suena es la grabación. Con un teclado, las teclas que no son de la canción suenan con su instrumento. */
	@Override
	public void gesto(byte que, int n, float fuerza, float dobla, float tarda) {
		Cancion c = this.cancion();
		if (c != null && c.conTeclas()) {
			if (que == CALLA) {
				c.gesto(que, n, fuerza, dobla);
			}
			if (que != NOTA || !c.tecla(n, fuerza)) {
				this.solo.gesto(que, n, fuerza, dobla, tarda);
			}
		} else if (que < CUERDA || fuerza > 0) {
			this.voz(que).gesto(que, n, fuerza, dobla, tarda);
		}
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		this.solo.genera(izq, der, cuantas);
		Cancion c = this.cancion;
		float meta = c == null ? 1 : this.conBase;
		for (int i = 0; i < cuantas && (c != null || this.suyo < .999F); i++) {
			this.suyo += (meta - this.suyo) * BAJA;
			izq[i] *= this.suyo;
			der[i] *= this.suyo;
		}
		if (c == null) {
			return;
		}
		if (c.callada()) {
			this.cancion = null;
			return;
		}
		if (this.uno.length < cuantas) {
			this.uno = new float[cuantas];
			this.otro = new float[cuantas];
		}
		c.genera(this.uno, this.otro, cuantas);
		for (int i = 0; i < cuantas; i++) {
			izq[i] += this.uno[i];
			der[i] += this.otro[i];
		}
	}

	@Override
	public boolean callada() {
		Cancion c = this.cancion;
		return this.solo.callada() && (c == null || c.callada());
	}
}
