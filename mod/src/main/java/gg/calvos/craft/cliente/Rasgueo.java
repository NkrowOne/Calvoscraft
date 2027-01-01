package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Cuerdas;
import gg.calvos.craft.juego.Cuerdas.Pieza;
import gg.calvos.craft.juego.Cuerdas.Serie;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Instrumento;
import java.util.Arrays;

/**
 * Tocar una guitarra. Con el clic derecho pulsado, el ratón pasa la mano por las seis cuerdas, y cada una suena al cruzarla: deprisa es un rasgueo y despacio, un arpegio;
 * cuanto más rápido, más fuerte. Un clic sin mover el ratón las rasguea todas. Los acordes se eligen con los números o con la rueda; en una pieza cambian solos,
 * y suenan las cuerdas que tocan en cada momento: el ritmo lo lleva el jugador. Lo que se ve, en {@link Cordaje}.
 */
final class Rasgueo {
	/** Cuántos grados giraría la vista con lo que hay que mover el ratón para pasar de una cuerda a la siguiente. */
	private static final float GRADOS = 5.5F;
	/** En cuerdas: lo que la mano se sale por arriba y por abajo, y lo que tiene que pasar de una para pulsarla. */
	private static final float ORILLA = .9F, PASA = .17F;
	/** Si la mano va a menos cuerdas por segundo, un clic rasguea solo; y lo que tarda entonces de una cuerda a otra, en milésimas. */
	private static final float QUIETA = 7, ENTRE = 9.5F;
	/** Lo que las cuerdas siguen sonando al soltar, en milésimas: así, la mano puede volver por el aire para dar otro golpe igual. */
	private static final int SIGUEN = 220, SIGUEN_EN_CANCION = 900;
	/** Qué parte de lo que dura un paso hay que esperar para poder dejarlo a medias. */
	private static final float PRONTO = .45F;

	private static Timbre timbre;
	private static Serie serie;
	private static Pieza pieza;
	/** La canción que se acompaña ({@link Acompana}), o null, y los trastes de su último acorde. */
	private static Tema tema;
	private static int[] iba;
	private static int acorde;
	/** Dónde está la mano: 0 es la cuerda más grave, que queda arriba, como en una guitarra de verdad; y a cuántas cuerdas por segundo va. */
	private static float mano = -ORILLA, rapidez;
	private static boolean pulsaba;
	/** A qué lado de cada cuerda está la mano: -1, por encima; 1, por debajo. */
	private static final int[] LADO = new int[6];
	/** Lo último que ha sonado en cada cuerda: cuándo, con cuánta fuerza y en qué traste; y si aún suena. */
	private static final long[] TOCO = new long[6];
	private static final float[] BRIO = new float[6];
	private static final int[] TRASTE = new int[6];
	private static final boolean[] SUENA = new boolean[6];
	private static long calla, solto;

	// La pieza que se sigue.
	private static int van, faltan;
	private static boolean empezado, completa;
	private static long empezo;

	private Rasgueo() {
	}

	/** Solo uno de los tres, la serie de acordes, la pieza o la canción, no es null. */
	static void elegir(Timbre t, Serie s, Pieza p, Tema cancion) {
		tema = cancion;
		iba = null;
		Acompana.elegir(t, cancion);
		timbre = t;
		serie = s;
		pieza = p;
		acorde = 0;
		mano = -ORILLA;
		rapidez = 0;
		pulsaba = false;
		completa = false;
		Arrays.fill(LADO, -1);
		Arrays.fill(TOCO, 0);
		if (p != null) {
			ir(0);
		}
		Cordaje.cambiar();
	}

	/** @param grados lo que giraría la vista hacia abajo */
	static void mueve(float grados, float dt, boolean pulsa) {
		float antes = mano, corre = grados / GRADOS;
		rapidez += (corre / Math.max(dt, .001F) - rapidez) * Math.min(1, dt / .02F);
		if (tema != null) {
			boolean andaba = Acompana.anda();
			Acompana.mueve(dt, pulsa && !pulsaba);
			if (!andaba) {
				// Ese clic empieza la canción: aún no rasguea.
				pulsaba = pulsa;
				return;
			}
			cambiar();
		}
		if (pulsa && !pulsaba) {
			if (completa) {
				completa = false;
				ir(0);
			}
			if (Math.abs(rapidez) < QUIETA) {
				barrer();
				antes = mano;
			}
		} else if (!pulsa && pulsaba) {
			solto = Solista.ahora();
		} else if (!pulsa && solto > 0 && Solista.ahora() - solto > (tema == null ? SIGUEN : SIGUEN_EN_CANCION)) {
			callar();
		}
		pulsaba = pulsa;
		mano = Math.clamp(antes + corre, -ORILLA, 5 + ORILLA);
		int hacia = mano > antes ? 1 : -1;
		for (int k = 0; k < 6; k++) {
			int c = hacia > 0 ? k : 5 - k;
			float roza = c + PASA * hacia;
			if (LADO[c] != hacia && (mano - roza) * hacia > 0) {
				LADO[c] = hacia;
				if (pulsa) {
					float cuando = Math.clamp((roza - antes) / (mano - antes), 0, 1);
					cruzar(c, hacia, Math.clamp(.26F + .145F * (float) (Math.log(1 + Math.abs(rapidez) / 4) / Math.log(2)), .2F, 1), cuando * Math.min(dt, .04F) * 1000);
				}
			}
		}
	}

	/** Un clic sin mover el ratón: la mano pasa sola hasta el otro lado. */
	private static void barrer() {
		int hacia = mano < 2.5F ? 1 : -1, ultima = -1, van = 0;
		int[] t = pieza == null ? trastes() : pieza.pasos().get(Rasgueo.van).trastes();
		int suyas = pieza == null ? 63 : faltan;
		for (int k = 0; k < 6; k++) {
			int c = hacia > 0 ? k : 5 - k;
			if (t[c] != Cuerdas.MUDA && (suyas & 1 << c) != 0) {
				cruzar(c, hacia, (hacia > 0 ? .68F : .58F) * (1 - .025F * van), ENTRE * van++);
				ultima = c;
			}
		}
		mano = pieza == null || ultima < 0 ? hacia > 0 ? 5 + ORILLA * .8F : -ORILLA * .8F : ultima + .5F * hacia;
		for (int c = 0; c < 6; c++) {
			LADO[c] = mano < c ? -1 : 1;
		}
	}

	/** La mano pasa por una cuerda. @param hacia 1, si va hacia las agudas, o -1 */
	private static void cruzar(int c, int hacia, float fuerza, float tarda) {
		if (tema != null && c == (hacia > 0 ? 2 : 3)) {
			Acompana.golpe();
		}
		if (pieza == null) {
			int t = trastes()[c];
			if (t != Cuerdas.MUDA) {
				pulsar(c, t, fuerza, tarda);
			}
			return;
		}
		if (completa) {
			return;
		}
		if ((faltan & 1 << c) == 0 && empezado && van + 1 < pieza.pasos().size() && pieza.pasos().get(van + 1).trastes()[c] != Cuerdas.MUDA) {
			// Puede ir ya por lo siguiente, y entonces lo que faltaba se deja; pero no si está de camino a la otra cuerda de este paso.
			boolean deCamino = (hacia > 0 ? faltan >> c : faltan & (1 << c) - 1) != 0;
			if (deCamino || Solista.ahora() - empezo < pieza.pasos().get(van).dura() * 50 * PRONTO) {
				return;
			}
			ir(van + 1);
		}
		if ((faltan & 1 << c) == 0) {
			return;
		}
		pulsar(c, pieza.pasos().get(van).trastes()[c], fuerza, tarda);
		faltan &= ~(1 << c);
		empezo = empezado ? empezo : Solista.ahora();
		empezado = true;
		if (faltan == 0) {
			if (van + 1 < pieza.pasos().size()) {
				ir(van + 1);
			} else {
				completa = true;
			}
		}
	}

	private static void ir(int paso) {
		van = paso;
		empezado = false;
		faltan = 0;
		int[] t = pieza.pasos().get(paso).trastes();
		for (int c = 0; c < 6; c++) {
			faltan |= t[c] == Cuerdas.MUDA ? 0 : 1 << c;
		}
	}

	private static void pulsar(int c, int traste, float fuerza, float tarda) {
		int n = Cuerdas.nota(c, traste);
		byte que = (byte) (Instrumento.CUERDA + c);
		// Siempre se pregunta: al rato de no tocar, la orquesta lo olvida.
		Orquesta.yo(timbre).gesto(que, n, fuerza, 0, tarda);
		Solista.APUNTES.apuntar(que, n, fuerza, 0, tarda);
		TOCO[c] = Solista.ahora() + (long) tarda;
		BRIO[c] = fuerza;
		TRASTE[c] = traste;
		SUENA[c] = true;
		Cordaje.salta(c, fuerza);
	}

	/** La mano se posa en las cuerdas. */
	static void callar() {
		pulsaba = false;
		solto = 0;
		boolean suena = false;
		for (int c = 0; c < 6; c++) {
			suena |= SUENA[c];
			SUENA[c] = false;
		}
		if (suena) {
			calla = Solista.ahora();
			Orquesta.yo(timbre).gesto(Instrumento.CALLA, 0, 0, 0);
			Solista.APUNTES.apuntar(Instrumento.CALLA, 0, 0, 0);
		}
	}

	// ---- Los acordes ----

	private static int[] trastes() {
		return tema != null ? Acompana.acorde().trastes() : serie.acordes().get(acorde).trastes();
	}

	/** En una canción, el acorde cambia solo. */
	private static void cambiar() {
		int[] ahora = trastes();
		if (iba != null && iba != ahora) {
			tapar(iba, ahora);
		}
		iba = ahora;
	}

	/** Al cambiar de acorde, las cuerdas que cambian de traste dejan de sonar, y las demás siguen. */
	static void acorde(int cual) {
		if (serie == null || cual < 0 || cual >= serie.acordes().size() || cual == acorde) {
			return;
		}
		int[] antes = trastes();
		acorde = cual;
		tapar(antes, trastes());
	}

	private static void tapar(int[] antes, int[] ahora) {
		for (int c = 0; c < 6; c++) {
			if (SUENA[c] && antes[c] != ahora[c]) {
				SUENA[c] = false;
				byte que = (byte) (Instrumento.TAPA + c);
				Orquesta.yo(timbre).gesto(que, 0, 0, 0);
				Solista.APUNTES.apuntar(que, 0, 0, 0);
			}
		}
	}

	/** @param hacia 1, al siguiente; -1, al anterior */
	static void gira(int hacia) {
		if (serie != null) {
			acorde(Math.floorMod(acorde + hacia, serie.acordes().size()));
		}
	}

	/** Si acompaña una canción que está sonando, y si ha llegado al final. */
	static boolean anda() {
		return tema != null && Acompana.anda();
	}

	static boolean acabada() {
		return tema != null && Acompana.acabada();
	}

	/** La mano se posa y, si sonaba una canción, se deja. */
	static void dejar() {
		callar();
		Acompana.dejar();
	}

	/** Si los números eligen acorde. */
	static boolean conAcordes() {
		return serie != null;
	}

	// ---- Para dibujarlo ----

	/**
	 * @param toco cuándo se pulsó cada cuerda por última vez, brio, con cuánta fuerza, y traste, en cuál; suena, si no se ha tapado
	 * @param paso por cuál va la pieza, y faltan, las cuerdas que quedan por pulsar de él, una por bit
	 */
	record Vista(Serie serie, int acorde, Pieza pieza, int paso, int faltan, boolean completa, float mano, float rapidez, boolean pulsa, long[] toco, float[] brio, int[] traste, boolean[] suena, long calla, Tema tema) {
		/** Dónde están los dedos de la mano izquierda. */
		int[] dedos() {
			return this.tema != null ? Acompana.acorde().trastes() : this.pieza == null ? this.serie.acordes().get(this.acorde).trastes() : this.pieza.pasos().get(this.paso).trastes();
		}
	}

	static Vista vista() {
		return new Vista(serie, acorde, pieza, van, faltan, completa, mano, rapidez, pulsaba, TOCO, BRIO, TRASTE, SUENA, calla, tema);
	}
}
