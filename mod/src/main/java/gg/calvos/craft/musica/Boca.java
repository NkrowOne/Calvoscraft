package gg.calvos.craft.musica;

/**
 * Lo que la mano le hace a una nota, además de cambiarla: si va y viene deprisa, la sacude; si suelta mientras baja de golpe, la deja caer, y si se queda entre dos, la dobla un poco.
 * No todos los instrumentos hacen las tres cosas ({@link gg.calvos.craft.juego.Timbre}).
 */
public final class Boca {
	/** En semitonos: lo que la mano se puede apartar sin que se note, y lo más que se dobla la nota. Y cuánto se dobla por cada uno que se aparta. */
	private static final float HOLGURA = .26F, DOBLA = .35F, TIRA = 1.2F;
	/** Cuánto hay que volver atrás para que cuente como una sacudida, en semitonos; en cuántos segundos tiene que llegar la siguiente; lo que suma cada una y lo que tarda en irse. */
	private static final float VUELVE = .12F, SIGUE = .22F, SUMA = .34F, SE_VA = .28F;
	/** En segundos: en cuánto se mide lo que corre la mano, lo que se recuerda y lo que tarda el centro en seguirla. */
	private static final float MIDE = .025F, RECUERDA = .09F, CENTRA = .14F;
	/** En semitonos por segundo: más despacio, la mano está quieta en la nota; más deprisa, va a otra, y entonces no dobla nada. */
	private static final float QUIETA = 4, DE_CAMINO = 9;
	/** Desde cuántos semitonos por segundo se deja caer, y los que cae, como poco y como mucho. */
	private static final float CAE = 20;
	private static final int POCO = 4, MUCHO = 9;

	private float va, extremo, hace = 9, sacude, corre, baja, centro = Float.NaN;
	private int sentido = 1;

	/** En cada imagen. @param sube cuántos semitonos ha movido la mano; @param donde a qué altura está; @param dt los segundos que han pasado */
	public void ve(float sube, float donde, float dt) {
		if (dt <= 0) {
			return;
		}
		this.corre += (sube / dt - this.corre) * (1 - (float) Math.exp(-dt / MIDE));
		// Lo más deprisa que ha bajado hace un momento.
		this.baja = Math.max(-this.corre, this.baja - this.baja * Math.min(1, dt / RECUERDA));
		this.va += sube;
		this.hace += dt;
		this.sacude -= this.sacude * Math.min(1, dt / SE_VA);
		if ((this.va - this.extremo) * this.sentido >= 0) {
			this.extremo = this.va;
		} else if (Math.abs(this.va - this.extremo) > VUELVE) {
			this.sentido = -this.sentido;
			this.extremo = this.va;
			this.sacude = this.hace < SIGUE ? Math.min(1, this.sacude + SUMA) : this.sacude;
			this.hace = 0;
		}
		this.centro = Float.isNaN(this.centro) ? donde : this.centro + (donde - this.centro) * (1 - (float) Math.exp(-dt / CENTRA));
	}

	/** Cuánto sacude la nota, de 0 a 1. */
	public float sacude() {
		return this.sacude < .1F ? 0 : this.sacude;
	}

	/** La altura que cuenta para elegir la nota: mientras se sacude, el centro de las sacudidas. */
	public float altura(float donde) {
		float s = Math.min(1, this.sacude * 2);
		return donde + (this.centro - donde) * s;
	}

	/** @param aparta a cuántos semitonos de la nota está la mano @return cuántos se dobla */
	public float dobla(float aparta) {
		float quieta = 1 - Math.clamp((Math.abs(this.corre) - QUIETA) / (DE_CAMINO - QUIETA), 0, 1);
		return Math.copySign(Math.min(DOBLA, Math.max(0, Math.abs(aparta) - HOLGURA) * TIRA), aparta) * quieta * (1 - Math.min(1, this.sacude * 2));
	}

	/** Cuántos semitonos cae la nota si se suelta ahora: ninguno, si la mano no baja de golpe. */
	public int cae() {
		return this.baja < CAE || this.sacude > .3F ? 0 : Math.clamp(Math.round(this.baja / 6), POCO, MUCHO);
	}
}
