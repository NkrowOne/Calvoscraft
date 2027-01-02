package gg.calvos.craft.musica;

import java.util.Random;

/**
 * Quedarse sin aire a mitad de una nota. Por debajo de {@link #FLOJO}, lo que se sopla ya no la sostiene: empieza a temblar, se cae un poco y se le va el brillo. Si se corta así,
 * a quien toca se le oye tomar una bocanada.
 */
final class Ahogo {
	/** La fuerza por debajo de la cual ya no se sostiene una nota. Nadie sopla tan flojo a propósito: la rueda no llega. */
	static final float FLOJO = .15F;
	/** Lo que baja una nota que se ahoga, en decibelios, y lo que se cae, en semitonos. Cuánto más baja y cuánto va y viene la altura cada vez que tiembla, y las veces por segundo. */
	private static final float BAJA = 6, CAE = .25F, TIEMBLA = 11, OSCILA = .3F, VECES = 7.4F;
	/** La bocanada, en segundos: lo que tarda en empezar y lo que dura. Y lo que se oye. */
	private static final float ESPERA = .09F, DURA = .46F, SUENA = .025F;

	private final Random azar;
	private float cuanto, temblor, vuelta, deriva, hacia, falta;
	/** Por dónde va la bocanada, en segundos, o más de lo que dura si no hay. */
	private float va = 9, a1, a2, b1, b2;

	Ahogo(Random azar) {
		this.azar = azar;
	}

	/** Lo que se ahoga con esa fuerza, de 0 a 1. */
	static float con(float fuerza) {
		return Math.clamp(1 - fuerza / FLOJO, 0, 1);
	}

	/** Un instante más de la nota. @param dt en segundos */
	void sopla(float fuerza, float dt) {
		this.cuanto = con(fuerza);
		this.falta -= dt;
		if (this.falta <= 0) {
			this.falta = .035F + .06F * this.azar.nextFloat();
			this.hacia = this.azar.nextFloat() * 2 - 1;
		}
		// Ni dos temblores iguales: unos llegan antes y otros son más hondos.
		this.deriva += (this.hacia - this.deriva) * (1 - (float) Math.exp(-dt / .022F));
		this.vuelta += VECES * (1 + .5F * this.deriva) * dt;
		this.vuelta -= (int) this.vuelta;
		this.temblor = Math.clamp(.5F - .38F * (float) Math.cos(2 * Math.PI * this.vuelta) + .3F * this.deriva, 0, 1);
	}

	/** Lo que tiembla: se nota enseguida, mucho antes que lo demás. */
	private float tiembla() {
		return (float) Math.sqrt(this.cuanto) * this.temblor;
	}

	float cuanto() {
		return this.cuanto;
	}

	/** Lo que baja, en decibelios. */
	float decibelios() {
		return BAJA * this.cuanto + TIEMBLA * this.tiembla();
	}

	/** Lo que se cae, en semitonos. */
	float semitonos() {
		return CAE * this.cuanto + OSCILA * this.tiembla();
	}

	/** Se corta la nota: si estaba ahogada, toma aire. */
	void corta() {
		if (this.cuanto > .5F) {
			this.va = -ESPERA;
		}
		this.cuanto = 0;
	}

	boolean jadea() {
		return this.va < DURA;
	}

	/** La siguiente muestra de la bocanada: aire que entra, cada vez más agudo. */
	float bocanada() {
		if (this.va >= DURA) {
			return 0;
		}
		this.va += 1F / Instrumento.HZ;
		float r = this.azar.nextFloat() * 2 - 1;
		if (this.va < 0) {
			return 0;
		}
		float x = this.va / DURA, sube = (float) Math.sin(Math.PI * Math.pow(x, .7)), hz = 900 + 1500 * x;
		// Dos resonancias de la boca sobre el soplido.
		float a = r + 1.93F * (float) Math.cos(2 * Math.PI * hz / Instrumento.HZ) * this.a1 - .9312F * this.a2;
		float b = r + 1.86F * (float) Math.cos(2 * Math.PI * 2.7F * hz / Instrumento.HZ) * this.b1 - .8649F * this.b2;
		this.a2 = this.a1;
		this.a1 = a;
		this.b2 = this.b1;
		this.b1 = b;
		return SUENA * sube * (a * .09F + b * .11F + r * .05F);
	}
}
