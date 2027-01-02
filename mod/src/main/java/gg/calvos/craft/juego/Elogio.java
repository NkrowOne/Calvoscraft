package gg.calvos.craft.juego;

/** Lo que se dice al acabar una canción, según lo que se ha acertado. En Java lo escribe cliente/Repaso; en Bedrock va dibujado, y el dibujo sale de aquí (herramientas/generar_teclas_bedrock.py). */
public enum Elogio {
	CERO(0, "A la próxima sale"), UNO(25, "Le vas cogiendo el punto"), DOS(50, "Va sonando"), TRES(70, "¡Bien tocada!"), CUATRO(85, "¡Qué bien suena!"), CINCO(95, "¡De diez!");

	/** Desde cuántas acertadas de cada cien. */
	private final int desde;
	public final String dice;

	Elogio(int desde, String dice) {
		this.desde = desde;
		this.dice = dice;
	}

	public static Elogio de(int tanto) {
		Elogio suyo = CERO;
		for (Elogio e : values()) {
			if (tanto >= e.desde) {
				suyo = e;
			}
		}
		return suyo;
	}

	/** Si es para celebrarlo. */
	public boolean celebra() {
		return compareTo(TRES) >= 0;
	}
}
