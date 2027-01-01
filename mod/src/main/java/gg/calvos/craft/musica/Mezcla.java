package gg.calvos.craft.musica;

/** Una voz, dentro de una sala y sin pasarse de volumen. */
public final class Mezcla {
	/** A partir de aquí se comprime, para que nunca se rompa. */
	private static final float TECHO = .72F;

	public final Instrumento voz;
	private final Sala sala = new Sala();
	private float[] uno = new float[0], otro = uno;
	private volatile float cuanta = .3F;
	private float ahora = .3F;

	public Mezcla(Instrumento voz) {
		this.voz = voz;
	}

	/** Cuánto eco se oye. */
	public void sala(float cuanta) {
		this.cuanta = cuanta;
	}

	public boolean callada() {
		return this.voz.callada() && this.sala.callada();
	}

	private static float limitar(float x) {
		float a = Math.abs(x);
		return a <= TECHO ? x : Math.copySign(TECHO + (1 - TECHO) * (float) Math.tanh((a - TECHO) / (1 - TECHO)), x);
	}

	/** @param canales con 2, una muestra para cada oído, alternas; con 1, una sola */
	public void genera(float[] sale, int cuantas, int canales) {
		if (this.uno.length < cuantas) {
			this.uno = new float[cuantas];
			this.otro = new float[cuantas];
		}
		this.voz.genera(this.uno, this.otro, cuantas);
		for (int i = 0; i < cuantas; i++) {
			this.ahora += (this.cuanta - this.ahora) * .0002F;
			float izq = this.uno[i], der = this.otro[i], centro = (izq + der) / 2, eco = this.sala.oido(0) * this.ahora;
			if (canales == 1) {
				sale[i] = limitar(centro + eco);
			} else {
				sale[2 * i] = limitar(izq + eco);
				sale[2 * i + 1] = limitar(der + this.sala.oido(1) * this.ahora);
			}
			this.sala.pasa(centro);
		}
	}
}
