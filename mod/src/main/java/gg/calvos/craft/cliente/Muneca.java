package gg.calvos.craft.cliente;

/** La muñeca de quien toca a su ritmo ({@link Avance}): el ratón, arriba y abajo, como con unas castañuelas ({@link Golpeo}). Cada vez que llega a un lado es un golpe. */
final class Muneca {
	/** Los grados que giraría la vista con lo que hay que mover el ratón de abajo arriba; cuánto tiene que apartarse para volver a dar; y lo despacio que puede llegar sin que cuente, en recorridos por segundo. */
	private static final float ANCHO = 8, APARTA = .45F, LENTA = 1.4F;
	/** En grados por segundo, lo que va una mano que da fuerte. */
	private static final float FUERTE = 450;

	/** De -1, arriba, a 1, abajo; y a cuántos grados por segundo va. */
	private float donde, rapidez;
	private boolean abajo = true, arriba = true;

	/** @param grados lo que giraría la vista hacia abajo @return con cuánta fuerza ha dado, de 0 a 1, o 0 si no ha llegado a ningún lado */
	float mueve(float grados, float dt) {
		this.rapidez += (grados / Math.max(dt, .001F) - this.rapidez) * Math.min(1, dt / .016F);
		this.donde = Math.clamp(this.donde + 2 * grados / ANCHO, -1, 1);
		boolean da = false;
		if (this.donde >= 1 && this.abajo) {
			this.abajo = false;
			da = true;
		} else if (this.donde <= -1 && this.arriba) {
			this.arriba = false;
			da = true;
		}
		this.abajo |= this.donde < 1 - APARTA;
		this.arriba |= this.donde > APARTA - 1;
		float va = Math.abs(this.rapidez);
		return da && va * 2 / ANCHO > LENTA ? Math.clamp(.97F + .2F * (float) (Math.log(va / FUERTE) / Math.log(2)), .2F, 1) : 0;
	}
}
