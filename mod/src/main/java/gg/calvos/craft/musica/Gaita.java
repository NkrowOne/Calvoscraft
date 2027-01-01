package gg.calvos.craft.musica;

/** Una gaita: el puntero, que se toca, y el roncón, que acompaña siempre con la misma nota. Los dos salen del mismo fuelle. */
public final class Gaita implements Instrumento {
	/** La nota del roncón, dos octavas por debajo del do del puntero, y cuánto suena. */
	private static final int RONCON = 48;
	private static final float CUANTO = .36F;
	/** En muestras: lo que espera al soltar, por si solo era para repetir la nota, y lo que dura un adorno. */
	private static final int SIGUE = HZ * 6 / 100, ADORNO = HZ * 45 / 1000;

	private final Soplo puntero, roncon;
	private volatile float nota = 72;
	private volatile boolean sopla;
	/** Cuántas veces se ha vuelto a tocar la misma nota sin que diera tiempo a callar. */
	private volatile int repite;
	private int repetidas, adorno, sigue;
	private float[] uno = new float[0], otro = this.uno;

	public Gaita(long semilla) {
		this.puntero = new Soplo("gaita", 45, .05F, semilla);
		this.roncon = new Soplo("roncon", 70, .22F, semilla + 1);
	}

	@Override
	public void gesto(byte que, int n, float fuerza, float dobla) {
		if (que == NOTA) {
			if (!this.sopla && Math.abs(n + dobla - this.nota) < .5F) {
				this.repite++;
			}
			this.nota = n + dobla;
		}
		this.sopla = que == NOTA;
	}

	@Override
	public boolean callada() {
		return !this.sopla && this.sigue <= 0 && this.puntero.callada() && this.roncon.callada();
	}

	@Override
	public void genera(float[] izq, float[] der, int cuantas) {
		if (this.uno.length < cuantas) {
			this.uno = new float[cuantas];
			this.otro = new float[cuantas];
		}
		if (this.repite != this.repetidas) {
			this.repetidas = this.repite;
			// Los gaiteros no pueden cortar el sonido: separan dos notas iguales con otra muy breve.
			this.adorno = this.sigue > 0 ? ADORNO : 0;
		}
		this.sigue = this.sopla ? SIGUE : this.sigue - cuantas;
		byte suena = this.sigue > 0 ? NOTA : CALLA;
		int n = Math.round(this.nota);
		this.puntero.gesto(suena, n + (this.adorno > 0 ? 2 : 0), .5F, this.nota - n);
		this.adorno -= cuantas;
		this.roncon.gesto(suena, RONCON, .5F, 0);
		this.puntero.genera(izq, der, cuantas);
		this.roncon.genera(this.uno, this.otro, cuantas);
		for (int i = 0; i < cuantas; i++) {
			izq[i] += this.uno[i] * CUANTO * 1.15F;
			der[i] += this.otro[i] * CUANTO * .85F;
		}
	}
}
