package gg.calvos.craft.musica;

/**
 * El dedo que elige la nota. La mano sube y baja sin escalones ({@link Mano}), pero lo que suena va de nota en nota, como con las llaves, los pistones, las teclas o los trastes de uno de verdad.
 * Las del camino no suenan: mientras la mano va deprisa, espera a que llegue, y si no acaba de pararse tiene que quedarse un momento en la nota para que cuente.
 */
public final class Dedo {
	/** En semitonos por segundo: más deprisa, la mano va de camino; más despacio, se ha parado. Al seguir una melodía tiene que pararse del todo: casi siempre va a otra nota. */
	private static final float DEPRISA = 24, PARADA = 10, QUIETA = 3;
	/** En segundos: lo que hay que quedarse en una nota si la mano no se ha parado, y lo más que se espera aunque siga moviéndose. Después, lo mismo al seguir una melodía. */
	private static final float SE_QUEDA = .045F, ESPERA = .11F, SE_QUEDA_MELODIA = .09F, ESPERA_MELODIA = .35F;
	/** En segundos: lo más que puede retrasarse la primera nota si la mano aún no ha llegado, y en cuánto se mide lo que corre y si ha echado a correr. */
	private static final float EMPIEZA = .06F, MIDE = .02F, PRONTO = .008F;
	/** Cuántos semitonos más cerca tiene que estar de la otra nota para cambiar. */
	private static final float HOLGURA = .22F;
	/** Qué parte de lo que se aparta la mano de la nota se ve, y lo que tarda la luz en llegar, en segundos. */
	private static final float SE_VE = .3F, LLEGA = .035F;
	/** Lo mismo, al resbalar sin escalones. */
	private static final float RESBALA = .012F;

	private final int[] escala;
	private final boolean melodia;
	private int nota, vista;
	private float antes, corre, pronto, espera, hace, aguarda, luz;

	/** @param melodia si sigue una melodía; @param escala las notas entre las que se mueve, de grave a aguda */
	public Dedo(float donde, boolean melodia, int... escala) {
		this.escala = escala;
		this.melodia = melodia;
		this.nota = this.vista = this.cerca(donde);
		this.antes = this.luz = donde;
	}

	private int cerca(float altura) {
		int mejor = this.escala[0];
		for (int n : this.escala) {
			mejor = Math.abs(n - altura) < Math.abs(mejor - altura) ? n : mejor;
		}
		return mejor;
	}

	private float corre() {
		return Math.max(this.corre, this.pronto);
	}

	/** @param altura por dónde va la mano; @param pulsa si se quiere tocar, y suena, si ya está sonando; @param busca la nota de la melodía que toca ahora, o -1; @param dt los segundos que han pasado */
	public void ve(float altura, boolean pulsa, boolean suena, int busca, float dt) {
		if (dt <= 0) {
			return;
		}
		float va = Math.abs(altura - this.antes) / dt;
		this.corre += (va - this.corre) * (1 - (float) Math.exp(-dt / MIDE));
		this.pronto += (va - this.pronto) * (1 - (float) Math.exp(-dt / PRONTO));
		this.antes = altura;
		this.aguarda = pulsa && !suena ? this.aguarda + dt : 0;
		int otra = this.cerca(altura);
		this.hace = otra == this.vista ? this.hace + dt : 0;
		this.vista = otra;
		if (!suena) {
			this.nota = otra;
			this.espera = 0;
		} else if (Math.abs(altura - this.nota) - Math.abs(altura - otra) > HOLGURA) {
			this.espera += dt;
			float corre = this.corre();
			if (corre < (this.melodia ? QUIETA : PARADA) || corre < DEPRISA && (otra == busca || this.hace > (this.melodia ? SE_QUEDA_MELODIA : SE_QUEDA)) || this.espera > (this.melodia ? ESPERA_MELODIA : ESPERA)) {
				this.nota = otra;
				this.espera = 0;
			}
		} else {
			this.espera = 0;
		}
		this.alumbra(suena ? this.nota + SE_VE * (altura - this.nota) : altura, dt);
	}

	/** Si ya puede sonar la primera nota: la mano ha llegado, o no se puede esperar más. */
	public boolean llega() {
		return this.corre() < PARADA || this.aguarda > EMPIEZA;
	}

	/** Va a esa nota sin esperar a la mano. */
	public void pon(int nota, float altura, float dt) {
		this.nota = this.vista = nota;
		this.antes = altura;
		this.corre = this.pronto = this.espera = this.hace = 0;
		this.alumbra(nota + SE_VE * (altura - nota), dt);
	}

	/** Resbala con la mano, sin escalones. */
	public void sigue(float altura, float dt) {
		float luz = this.luz;
		this.pon(this.cerca(altura), altura, dt);
		this.luz = luz + (altura - luz) * (1 - (float) Math.exp(-dt / RESBALA));
	}

	private void alumbra(float adonde, float dt) {
		this.luz += (adonde - this.luz) * (1 - (float) Math.exp(-dt / LLEGA));
	}

	/** La que suena. */
	public int nota() {
		return this.nota;
	}

	/** Dónde se dibuja: sin tocar, donde la mano; si no, en la nota que suena, pero se nota hacia dónde tira. */
	public float luz() {
		return this.luz;
	}
}
