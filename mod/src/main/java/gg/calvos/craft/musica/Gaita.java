package gg.calvos.craft.musica;

/** Una gaita: el puntero, que se toca, y el roncón, que acompaña siempre con la misma nota. Los dos salen del mismo fuelle: si se queda sin aire, caen y tiemblan los dos, y el puntero calla antes. */
public final class Gaita implements Instrumento {
	/** La nota del roncón, dos octavas por debajo del do del puntero, y cuánto suena. */
	private static final int RONCON = 48;
	private static final float CUANTO = .57F;
	/** En muestras: lo que espera al soltar, por si solo era para repetir la nota, y lo que dura un adorno. */
	private static final int SIGUE = HZ * 6 / 100, ADORNO = HZ * 45 / 1000;

	/** Al quedarse sin aire: lo que tarda en vaciarse el fuelle, en segundos; cuántos semitonos caen el puntero y el roncón, cuántas veces por segundo tiemblan, y con qué parte del aire calla el puntero. */
	private static final float VACIA = 1.6F, CAE_EL_PUNTERO = 7, CAE_EL_RONCON = 8, TIEMBLA = 5.3F, CALLA_ANTES = .36F;

	private final Soplo puntero, roncon;
	private volatile float nota = 72;
	private volatile boolean sopla, desinfla;
	/** Cuántas veces se ha vuelto a tocar la misma nota sin que diera tiempo a callar. */
	private volatile int repite;
	private int repetidas, adorno, sigue;
	private float aire = 1, nivel = 1;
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
		this.desinfla = que == CALLA && n > 0;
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
		if (this.sopla) {
			this.aire = 1;
			this.sigue = SIGUE;
		} else if (this.desinfla && this.sigue > 0 && this.aire > 0) {
			this.aire -= cuantas / (HZ * VACIA);
		} else {
			this.sigue -= cuantas;
		}
		float falta = 1 - Math.max(0, this.aire), tiembla = falta * (float) Math.sin(2 * Math.PI * TIEMBLA * VACIA * falta);
		float alta = this.nota - CAE_EL_PUNTERO * falta * falta + .9F * tiembla, grave = -CAE_EL_RONCON * falta * falta * falta + .5F * tiembla;
		byte suena = this.sigue > 0 ? NOTA : CALLA;
		int n = Math.round(alta);
		this.puntero.gesto(this.aire > CALLA_ANTES ? suena : CALLA, n + (this.adorno > 0 ? 2 : 0), .5F, alta - n);
		this.adorno -= cuantas;
		this.roncon.gesto(suena, RONCON, .5F, grave);
		this.puntero.genera(izq, der, cuantas);
		this.roncon.genera(this.uno, this.otro, cuantas);
		float hacia = (float) Math.sqrt(Math.max(.05F, 1 - .9F * falta * falta)), paso = (hacia - this.nivel) / Math.max(1, cuantas);
		for (int i = 0; i < cuantas; i++) {
			this.nivel += paso;
			izq[i] = (izq[i] + this.uno[i] * CUANTO * 1.15F) * this.nivel;
			der[i] = (der[i] + this.otro[i] * CUANTO * .85F) * this.nivel;
		}
	}
}
