package gg.calvos.craft.musica;

/** La altura de lo que suena, que va donde la mano sin escalones. Las órdenes llegan a saltos, una por imagen del juego: lo que cambia entre dos se reparte en lo que han tardado en llegar. */
final class Desliza {
	/** En segundos. Si pasa más tiempo sin órdenes, la siguiente no viene de otra: llega en lo que dice PRONTO. Y lo mínimo en lo que se reparte una. */
	private static final float DESPACIO = .085F, PRONTO = .01F, MINIMO = .004F;
	/** Una nota que llega de golpe, de una melodía que suena sola: a partir de cuántos semitonos y de cuánto rato sin otra, y lo que tarda el recorrido, en segundos. */
	private static final float SALTO = .9F, RATO = .05F, TARDA = .045F, POR_TONO = .004F;

	/** Lo que redondea las esquinas, en segundos, y si las notas que llegan de golpe también se deslizan. */
	private final float redondea;
	private final boolean saltos;
	private float desde, sigue, hacia, tarda = MINIMO, hace = 1, previa, altura;
	private boolean salta;

	Desliza(float redondea, boolean saltos) {
		this.redondea = redondea;
		this.saltos = saltos;
	}

	/** Empieza a esa altura. */
	void pon(float altura) {
		this.desde = this.sigue = this.hacia = this.previa = this.altura = altura;
		this.hace = 1;
	}

	/** @param pide dónde está la mano; @param dt los segundos que pasan; @return la altura que suena */
	float ve(float pide, float dt) {
		this.hace += dt;
		if (pide != this.hacia) {
			float cuanto = Math.abs(pide - this.sigue);
			this.salta = this.saltos && cuanto > SALTO && this.hace > RATO;
			this.tarda = this.salta ? TARDA + POR_TONO * cuanto : this.hace > DESPACIO ? PRONTO : Math.max(this.hace, MINIMO);
			this.desde = this.sigue;
			this.hacia = pide;
			this.hace = 0;
		}
		float x = Math.min(1, (this.hace + dt) / this.tarda), k = 1 - (float) Math.exp(-dt / this.redondea);
		this.sigue = this.desde + (this.hacia - this.desde) * (this.salta ? x * x * (3 - 2 * x) : x);
		this.previa += (this.sigue - this.previa) * k;
		this.altura += (this.previa - this.altura) * k;
		return this.altura;
	}

	float altura() {
		return this.altura;
	}
}
