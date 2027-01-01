package gg.calvos.craft.musica;

/**
 * La mano izquierda del acordeón: un bajo y unos acordes al compás de un baile. Quien toca pone la melodía con la derecha, y aquí se elige, compás a compás, el acorde que le va.
 * En una melodía escrita, los acordes también lo están. Lo que se pide son las teclas de {@link Acordeon}.
 */
public final class Bajos {
	/** A quién se le pide. @param tarda lo que falta para que suene, en milésimas */
	public interface Pide {
		void gesto(byte que, int n, float tarda);
	}

	/** Lo que se adelanta cada golpe al pedirlo, en milésimas: así va siempre a compás, aunque el juego dé tirones. */
	private static final float ANTES = 45;
	/** Lo que se le perdona a un golpe que ya ha pasado cuando quien toca se adelanta, en milésimas. */
	private static final float PERDONA = 60;
	/** Lo que vale que la nota sea del acorde, y lo que estorba si choca con él. */
	private static final float SUYA = 1.5F, CHOCA = -1.8F, AJENA = -.5F;
	/** Lo que cansa cada compás de más en el mismo acorde. */
	private static final float CANSA = .4F;

	private static final int BAJO = 0, QUINTA = 1, ACORDE = 2;
	/** Los acordes que se usan, y lo natural que es ir de cada uno (la fila) a cada otro. En mayor: do, fa, sol séptima, la menor, re menor y mi menor. En menor: la menor, re menor, mi séptima, fa y do. */
	private static final int[] MAYORES = {Acordeon.MAYOR, Acordeon.MAYOR + 5, Acordeon.SEPTIMA + 7, Acordeon.MENOR + 9, Acordeon.MENOR + 2, Acordeon.MENOR + 4},
		MENORES = {Acordeon.MENOR + 9, Acordeon.MENOR + 2, Acordeon.SEPTIMA + 4, Acordeon.MAYOR + 5, Acordeon.MAYOR};
	private static final float[][] VA_MAYOR = {{.3F, .6F, .7F, .5F, .3F, .1F}, {.6F, .2F, .7F, .1F, .3F, 0}, {1, 0, .3F, .4F, -.3F, 0}, {.3F, .6F, .4F, .2F, .6F, .2F}, {.1F, .1F, .9F, .2F, .1F, 0}, {.2F, .6F, .1F, .6F, .2F, -.2F}},
		VA_MENOR = {{.3F, .6F, .8F, .5F, .2F}, {.5F, .2F, .8F, .1F, .2F}, {1, 0, .3F, .5F, -.2F}, {.2F, .4F, .9F, .1F, .5F}, {.3F, .3F, .5F, .5F, .1F}};
	/** Lo que pide cada compás de una frase de ocho: empezar y acabar en casa, y quedarse a la mitad en el que pide seguir. */
	private static final float[][] LUGAR = {{.5F, 0, 0}, {0, .1F, 0}, {0, .1F, 0}, {-.3F, 0, .4F}, {.3F, 0, 0}, {0, .2F, 0}, {-.3F, .1F, .4F}, {.7F, 0, -.3F}};

	/** Cada baile, con el registro que le va. */
	public enum Baile {
		VALS(360, 3, Acordeon.MUSETTE, MAYORES, VA_MAYOR, new float[][] {{0, BAJO, .72F}, {1, ACORDE, .38F}, {2, ACORDE, .38F}}),
		POLCA(250, 4, Acordeon.LLENO, MAYORES, VA_MAYOR, new float[][] {{0, BAJO, .7F}, {1, ACORDE, .42F}, {2, QUINTA, .7F}, {3, ACORDE, .42F}}),
		TANGO(205, 8, Acordeon.BANDONEON, MENORES, VA_MENOR, new float[][] {{0, BAJO, 1.7F}, {3, ACORDE, .7F}, {4, QUINTA, 1.4F}, {6, ACORDE, 1.1F}}),
		TARANTELA(170, 3, Acordeon.MUSETTE, MENORES, VA_MENOR, new float[][] {{0, BAJO, 1.3F}, {2, ACORDE, .7F}});

		/** Lo que dura un pulso, en milésimas, y los que tiene el compás. */
		private final float pulso;
		private final int pulsos;
		public final int registro;
		private final int[] acordes;
		private final float[][] va, golpes;

		/** @param golpes cuándo, qué y cuánto dura cada uno, en pulsos */
		Baile(float pulso, int pulsos, int registro, int[] acordes, float[][] va, float[][] golpes) {
			this.pulso = pulso;
			this.pulsos = pulsos;
			this.registro = registro;
			this.acordes = acordes;
			this.va = va;
			this.golpes = golpes;
		}

		/** @param lleva cuántos compases lleva ya el acorde: si solo hay un bajo en cada uno, va de la raíz a la quinta y vuelve */
		private int tecla(int acorde, int que, int lleva) {
			return que == ACORDE ? acorde : Acordeon.BAJO + (acorde + (que == QUINTA || this.pulsos == 3 && lleva % 2 == 0 ? 7 : 0)) % 12;
		}
	}

	public final Baile baile;
	/** Lo escrito ({@link #escribe}), o null si se elige sobre la marcha, y lo que dura cada uno de sus tics, en milésimas. */
	private final int[] escrito;
	private final float tic;
	/** El acorde, por su lugar entre los del baile, y cuántos compases lleva. */
	private int acorde, lleva;
	private int compas, golpe;

	public Bajos(Baile baile) {
		this(baile, null, 0);
	}

	/** @param escrito lo que toca ({@link #escribe}); @param tic lo que dura cada uno, en milésimas */
	public Bajos(Baile baile, int[] escrito, float tic) {
		this.baile = baile;
		this.escrito = escrito;
		this.tic = tic;
		this.empieza();
	}

	/** Desde el principio. */
	public void empieza() {
		this.compas = this.golpe = this.lleva = 0;
		this.acorde = -1;
	}

	/** Lo que toca con una melodía escrita. @param tics los que dura un pulso, y antes, los que pasan hasta el primer compás; @param acordes uno por compás @return de tres en tres: en qué tic empieza, qué tecla y cuántos dura */
	public static int[] escribe(Baile b, int tics, int antes, int... acordes) {
		int[] r = new int[acordes.length * b.golpes.length * 3];
		int k = 0, lleva = 0;
		for (int c = 0; c < acordes.length; c++) {
			lleva = c > 0 && acordes[c] == acordes[c - 1] ? lleva + 1 : 1;
			for (float[] g : b.golpes) {
				r[k++] = antes + Math.round((c * b.pulsos + g[0]) * tics);
				r[k++] = b.tecla(acordes[c], (int) g[1], lleva);
				r[k++] = Math.max(1, Math.round(g[2] * tics));
			}
		}
		return r;
	}

	/** Los semitonos del acorde, desde su raíz. */
	private static int[] notas(int acorde) {
		return acorde >= Acordeon.SEPTIMA ? new int[] {0, 4, 7, 10} : new int[] {0, acorde >= Acordeon.MENOR ? 3 : 4, 7};
	}

	/** Lo bien que suena una nota sobre un acorde. */
	private static float va(int acorde, int nota) {
		float mejor = AJENA;
		for (int s : notas(acorde)) {
			int d = Math.floorMod(nota - acorde - s, 12);
			if (d == 0) {
				return s == 10 ? SUYA * .8F : SUYA;
			}
			// Un semitono por encima de una de las suyas.
			mejor = d == 1 ? CHOCA : mejor;
		}
		return mejor;
	}

	private void elige(int nota) {
		int mejor = 0;
		float gana = -99;
		for (int i = 0; i < this.baile.acordes.length; i++) {
			float[] lugar = LUGAR[this.compas % LUGAR.length];
			float v = va(this.baile.acordes[i], nota) + (i < 3 ? lugar[i] : 0) + (this.acorde < 0 ? i == 0 ? .6F : 0 : this.baile.va[this.acorde][i]) - (i == this.acorde ? CANSA * Math.max(0, this.lleva - 1) : 0);
			if (v > gana) {
				gana = v;
				mejor = i;
			}
		}
		this.lleva = mejor == this.acorde ? this.lleva + 1 : 1;
		this.acorde = mejor;
	}

	/** Avanza hasta ese momento y pide lo que toca. @param ms por dónde va, y tope, hasta dónde se puede adelantar; @param nota la de la derecha */
	public void avanza(float ms, float tope, int nota, Pide a) {
		float hasta = Math.min(ms + ANTES, tope);
		if (this.escrito != null) {
			for (; this.golpe < this.escrito.length && this.escrito[this.golpe] * this.tic < hasta; this.golpe += 3) {
				this.pide(a, this.escrito[this.golpe + 1], this.escrito[this.golpe] * this.tic - ms, this.escrito[this.golpe + 2] * this.tic);
			}
			return;
		}
		for (;;) {
			float[] g = this.baile.golpes[this.golpe];
			float cuando = (this.compas * this.baile.pulsos + g[0]) * this.baile.pulso;
			if (cuando >= hasta) {
				return;
			}
			int que = (int) g[1];
			if (this.golpe == 0 || que == ACORDE && va(this.baile.acordes[this.acorde], nota) == CHOCA) {
				this.elige(nota);
			}
			this.pide(a, this.baile.tecla(this.baile.acordes[this.acorde], que, this.lleva), cuando - ms, g[2] * this.baile.pulso);
			this.golpe = (this.golpe + 1) % this.baile.golpes.length;
			this.compas += this.golpe == 0 ? 1 : 0;
		}
	}

	private void pide(Pide a, int n, float falta, float dura) {
		if (falta < -PERDONA) {
			return;
		}
		a.gesto(Instrumento.NOTA, n, Math.max(0, falta));
		a.gesto(Instrumento.SUELTA, n, Math.max(0, falta) + dura);
	}
}
