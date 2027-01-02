package gg.calvos.craft.cliente;

/**
 * Por dónde va lo que se dibuja de una pieza cuyo tiempo lleva quien toca. La música salta a cada golpe y espera al siguiente; lo que se ve va con ella, pero sin tirones:
 * un golpe antes o después de su hora solo se nota en que corre algo más o algo menos, y al esperar frena, en vez de pararse en seco.
 */
final class Marcha {
	/** Lo deprisa que alcanza a la música, por segundo; en cuántos segundos frena; y a cuántos segundos de ella ya no la alcanza: salta. */
	private static final float ALCANZA = 20, FRENA = .08F, SALTA = 4;

	private float donde = Float.NaN, va;

	/** Un instante más. @param libre dónde estaría la música si no esperase; @param tope dónde espera; @param corre lo que avanza en un segundo; @param anda si no está parada; @param dt en segundos @return por dónde va lo que se dibuja */
	float sigue(float libre, float tope, float corre, boolean anda, float dt) {
		float pasa = Math.max(0, libre - tope), cabe = corre * FRENA, frena = (float) Math.exp(-pasa / cabe);
		float meta = Math.min(libre, tope) + cabe * (1 - frena), suya = anda ? corre * frena : 0, lejos = this.donde - meta;
		if (!(Math.abs(lejos) < SALTA * corre)) {
			this.donde = meta;
			this.va = suya;
			return meta;
		}
		// Un muelle que llega sin pasarse: ni lo que lleva recorrido ni su velocidad cambian de golpe.
		float e = lejos + suya * dt, ev = this.va - suya, t = (ev + ALCANZA * e) * dt, queda = (float) Math.exp(-ALCANZA * dt);
		float sale = meta + (e + t) * queda;
		if (sale < this.donde && lejos < corre) {
			// Va un poco por delante: espera a la música, en vez de volver atrás.
			this.va = 0;
			return this.donde;
		}
		this.donde = sale;
		this.va = suya + (ev - ALCANZA * t) * queda;
		return sale;
	}
}
