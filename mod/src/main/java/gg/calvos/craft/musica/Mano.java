package gg.calvos.craft.musica;

/**
 * La mano que sube y baja al tocar, sin escalones. Pasar de una nota a la siguiente cuesta lo mismo en toda la escala, porque en la pantalla todas están a la misma distancia.
 * En casi todos los instrumentos, lo que suena lo elige el dedo ({@link Dedo}), que va de nota en nota. En una trompeta va siempre con ella, como la vara de un trombón: mientras no se suelta,
 * entre dos notas se oye el camino.
 * En cuanto se queda quieta, acaba de ponerse sola en la nota más cercana. Las alturas van como en MIDI, con decimales.
 */
public final class Mano {
	/** Lo que puede pasarse por los extremos, en semitonos. */
	private static final float MARGEN = .45F;
	/** En semitonos por segundo: más despacio, no va a ninguna parte. En semitonos: lo que se recuerda de lo que se ha movido, y hasta dónde es solo que le tiembla el pulso. */
	private static final float DESPACIO = 1.2F, RECUERDA = .06F, TIEMBLA = .035F;
	/** Lo que tarda en llegar a la nota cuando se queda quieta, y lo que tarda en empezar a ir hacia ella con ganas, en segundos. */
	private static final float AFINA = .07F, EMPIEZA = .09F;
	/** Cuánto más cerca parece la nota a la que conviene ir. */
	private static final float CONVIENE = .65F;
	/** Lo que hay que mover el ratón para pasar de una nota a la siguiente, en semitonos. En una escala con muchas notas juntas, menos: algo más de lo que hay entre ellas. */
	private static final float PASO = 2, JUNTAS = 1.2F;
	/** Lo que se recuerda que una nota la ha acercado, en segundos. */
	private static final float OLVIDA = .25F;
	/** Lo que suena, si va con la mano o si aún no va a ningún sitio. */
	private static final int CON_ELLA = -1, QUIETO = -2;

	/** Algo que va hacia un sitio como lo haría una mano: sale despacio, coge velocidad y llega despacio. */
	private static final class Muelle {
		float x, lleva;
		boolean tira;

		/** @param tarda lo que tarda en recorrer la mayor parte, en segundos */
		void ve(float meta, float dt, float tarda) {
			float w = 2.15F / tarda, falta = this.x - meta, e = (float) Math.exp(-w * dt), k = (this.lleva + w * falta) * dt;
			this.x = meta + (falta + k) * e;
			this.lleva = (this.lleva - w * k) * e;
			this.tira = true;
		}

		/** Si ya no tira nadie de él, pierde la velocidad. */
		void descansa() {
			this.lleva = this.tira ? this.lleva : 0;
			this.tira = false;
		}
	}

	private final int[] escala;
	private final float paso;
	private final Muelle donde = new Muelle();
	private float movida, quieta, abajo = MARGEN;
	/** Cuántas notas la ha acercado hace un momento la que la llama. */
	private float acercada;
	/** Lo que suena: a qué altura está, hacia qué nota va, lo que le faltaba al salir hacia ella y qué parte del tiempo ha pasado, de 0 a 1. */
	private float suena, falta, pasa;
	private int hacia;

	/** @param escala las notas con las que se afina, de grave a aguda */
	public Mano(float donde, int... escala) {
		this.escala = escala;
		this.paso = escala.length < 2 ? PASO : Math.min(PASO, JUNTAS * (escala[escala.length - 1] - escala[0]) / (escala.length - 1));
		this.donde.x = this.cabe(donde);
		this.clava(this.donde.x);
	}

	/** En qué lugar de la escala cae una altura: 0 es la primera nota, y 1,5, a medio camino entre la segunda y la tercera. */
	public static float lugar(int[] escala, float altura) {
		int i = 0;
		while (i < escala.length - 2 && altura > escala[i + 1]) {
			i++;
		}
		return escala.length < 2 ? (altura - escala[0]) / PASO : i + (altura - escala[i]) / (escala[i + 1] - escala[i]);
	}

	/** Al revés: la altura que hay en ese lugar. */
	public static float altura(int[] escala, float lugar) {
		int i = Math.clamp((int) Math.floor(lugar), 0, Math.max(0, escala.length - 2));
		return escala[i] + (lugar - i) * (escala.length < 2 ? PASO : escala[i + 1] - escala[i]);
	}

	private float cabe(float altura) {
		return Math.clamp(altura, this.escala[0] - this.abajo, this.escala[this.escala.length - 1] + MARGEN);
	}

	/**
	 * El ratón la mueve: antes que nada, en cada imagen. Lo que ya la ha acercado la nota a la que va no se suma a su gesto: si no, se pasaría de largo.
	 * @param sube cuántos semitonos, si entre cada nota y la siguiente hay dos; @param dt los segundos que han pasado
	 */
	public void mueve(float sube, float dt) {
		this.donde.descansa();
		float va = sube / this.paso, hecho = va * this.acercada > 0 ? Math.copySign(Math.min(Math.abs(va), Math.abs(this.acercada)), va) : 0;
		this.acercada = (this.acercada - hecho) * (float) Math.exp(-dt / OLVIDA);
		this.donde.x = this.cabe(altura(this.escala, lugar(this.escala, this.donde.x) + va - hecho));
		this.movida = Math.clamp(this.movida + Math.abs(sube) - DESPACIO * dt, 0, RECUERDA);
		this.quieta = Math.clamp(this.quieta + (this.movida > TIEMBLA ? -6 : 1) * dt, 0, EMPIEZA);
	}

	/** Si está quieta, se afina. @param conviene la nota a la que conviene ir, o -1 */
	public void afina(float dt, int conviene) {
		if (this.quieta > 0) {
			this.donde.ve(this.nota(conviene), dt, AFINA * EMPIEZA / this.quieta);
		}
	}

	/** La llama una nota. @param tarda lo que tarda en recorrer la mayor parte, en segundos */
	public void atrae(float nota, float dt, float tarda) {
		float antes = lugar(this.escala, this.donde.x);
		this.donde.ve(nota, dt, tarda);
		this.acercada += lugar(this.escala, this.donde.x) - antes;
	}

	/** Empieza una nota: la mano se pone justo en ella, y lo que suena también. */
	public void empieza(float nota) {
		this.donde.x = this.cabe(nota);
		this.donde.lleva = 0;
		this.clava(this.donde.x);
	}

	/** Empieza una nota sin mover la mano: lo que suena está ya en ella. */
	public void clava(float nota) {
		this.suena = nota;
		this.hacia = QUIETO;
	}

	/** Empieza a bajar la nota que suena: el sonido está en ella y la mano, ya algo más abajo. @param hasta cuánto puede pasarse de la más grave, en semitonos */
	public void baja(float adonde, float nota, float hasta) {
		this.abajo = hasta;
		this.donde.x = this.cabe(adonde);
		this.donde.lleva = 0;
		this.clava(nota);
	}

	/** Ya no la baja: los extremos vuelven a ser los de siempre. */
	public void sube() {
		this.abajo = MARGEN;
	}

	/**
	 * Lleva lo que suena hasta una nota, sin mover la mano: sale despacio, llega despacio, justo en ese tiempo, y no se pasa por mucho que se mueva ella.
	 * @param cual para saber si es otra: entonces sale hacia ella desde donde esté; @param nota su altura, que puede ir cambiando; @param tarda en segundos
	 */
	public void corrige(int cual, float nota, float dt, float tarda) {
		if (cual != this.hacia) {
			this.hacia = cual;
			this.falta = this.suena - nota;
			this.pasa = 0;
		}
		this.pasa = Math.min(1, this.pasa + dt / tarda);
		this.suena = nota + this.falta * (1 - this.pasa * this.pasa * (3 - 2 * this.pasa));
	}

	/** Lo que suena vuelve donde la mano en ese tiempo y, después, va con ella sin retraso. */
	public void suelta(float dt, float tarda) {
		this.corrige(CON_ELLA, this.donde.x, dt, tarda);
	}

	/** No la deja salir de entre esas dos alturas. */
	public void limita(float una, float otra) {
		this.donde.x = Math.clamp(this.donde.x, Math.min(una, otra), Math.max(una, otra));
	}

	/** La altura a la que está. */
	public float donde() {
		return this.donde.x;
	}

	/** La altura de lo que suena si va con ella. */
	public float suena() {
		return this.cabe(this.suena);
	}

	/** La nota de la escala que tiene más cerca. */
	public int nota() {
		return this.nota(-1);
	}

	private int nota(int conviene) {
		int mejor = this.escala[0];
		float suyo = Float.MAX_VALUE;
		for (int n : this.escala) {
			float d = Math.abs(n - this.donde.x) * (n == conviene ? CONVIENE : 1);
			if (d < suyo) {
				suyo = d;
				mejor = n;
			}
		}
		return mejor;
	}
}
