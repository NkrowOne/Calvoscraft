package gg.calvos.craft.musica;

/** Un filtro de segundo orden. */
final class Filtro {
	private final float b0, b1, b2, a1, a2;
	private float x, y;

	/** @param tipo b, deja pasar los graves; a, los agudos; p, sube o baja una zona tantos decibelios */
	Filtro(char tipo, double hz, double q, double dB, double ritmo) {
		double w = 2 * Math.PI * hz / ritmo, c = Math.cos(w), s = Math.sin(w) / (2 * q), g = Math.pow(10, dB / 40);
		double a0 = tipo == 'p' ? 1 + s / g : 1 + s, m = tipo == 'b' ? 1 - c : 1 + c;
		this.b0 = (float) ((tipo == 'p' ? 1 + s * g : m / 2) / a0);
		this.b1 = (float) ((tipo == 'p' ? -2 * c : tipo == 'b' ? m : -m) / a0);
		this.b2 = (float) ((tipo == 'p' ? 1 - s * g : m / 2) / a0);
		this.a1 = (float) (-2 * c / a0);
		this.a2 = (float) ((tipo == 'p' ? 1 - s / g : 1 - s) / a0);
	}

	float pasa(float e) {
		float r = this.b0 * e + this.x;
		this.x = this.b1 * e - this.a1 * r + this.y;
		this.y = this.b2 * e - this.a2 * r;
		return r;
	}
}
