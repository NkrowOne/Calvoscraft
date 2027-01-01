package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Dedo;
import gg.calvos.craft.musica.Mano;
import java.util.Arrays;

/**
 * Tocar una canción con su base ({@link Tema}). Sigue su curso sin esperar a nadie: cada nota llega a la luz cuando le toca, y suena si se mantiene el clic con la mano
 * cerca de su altura. Está pensado para quien no ha tocado nunca: la nota que toca atrae a la mano, y entrar un poco antes o un poco después también vale.
 * Lo que suena va siempre donde la mano: sin soltar, de una nota a otra se pasa deslizándose. Solo las guitarras que llevan el ritmo cambian de golpe, como un acorde.
 * Lo que se ve, en {@link Partitura}.
 */
final class Actuacion {
	/** A cuántas filas de la nota se sigue acertando. */
	private static final float CERCA = 1.35F;
	/** En milésimas: cuánto antes se puede entrar en una nota, cuánto antes sale la mano hacia ella si viene de otra, y cuánto tarda en darse por terminada. */
	private static final int ANTES = 200, SALE = 55, DESPUES = 60;
	/** En segundos: lo que tarda el sonido en deslizarse hasta la nota que toca, según lo larga que sea, y lo que tarda la mano en ir hacia la que viene. Y desde cuándo la llama, en milésimas. */
	private static final float DESLIZA = .16F, DEPRISA = .034F, DESPACIO = .08F, LLAMA = .3F;
	private static final int LLEGA = 450;
	/** En un acordeón, cuánto antes de su hora se aprieta la tecla siguiente, en milésimas. */
	private static final int TECLA = 12;
	/** Una nota está acertada si ha sonado esta parte o estas milésimas. */
	private static final float PARTE = .4F;
	private static final int BASTA = 250;
	/** Tras tantas notas seguidas sin tocar nada, la canción se deja. */
	private static final int SE_DEJA = 9;
	/** Cada cuánto se apunta lo que se acierta, en milésimas. */
	static final int MARCA = 20;

	private static Timbre timbre;
	private static Tema tema;
	private static Orquesta.Musico musico;
	/** Las alturas que lleva, de grave a aguda, y la de cada nota. */
	private static int[] filas = {}, notas = {};
	private static Mano mano;
	/** En un acordeón, el que aprieta las teclas; si no, null. */
	private static Dedo dedo;
	/** A cuántos semitonos de la nota se acierta. */
	private static float cerca, pos;
	private static boolean anda, acabada, pedida, pulsaba, gastado, sonaba, suena, tocado, repite;
	private static boolean[] marcas = {};
	private static int van, aciertos, falladas, tocada;
	private static Curso curso;

	private Actuacion() {
	}

	static void elegir(Timbre t, Tema cual) {
		timbre = t;
		tema = cual;
		int baja = cual.baja(t.aguda());
		filas = Arrays.stream(cual.filas()).map(n -> n - baja).toArray();
		notas = new int[cual.cuantas()];
		Arrays.setAll(notas, i -> cual.nota(i) - baja);
		cerca = CERCA * (filas[filas.length - 1] - filas[0]) / Math.max(1, filas.length - 1);
		mano = new Mano(notas[0], filas);
		dedo = t.salta() ? new Dedo(notas[0], filas) : null;
		pos = 0;
		anda = acabada = pedida = suena = false;
		marcas = new boolean[cual.dura() / MARCA + 2];
		pulsaba = true;
		TemaAbierto.de(cual);
	}

	private static void empezar() {
		Arrays.fill(marcas, false);
		pos = van = aciertos = falladas = 0;
		anda = gastado = true;
		acabada = pedida = repite = false;
		tocada = -1;
		musico = Orquesta.yo(timbre);
		curso = new Curso(timbre, tema, Solista.APUNTES);
		Partitura.cambiar();
	}

	/** La deja: la base se va apagando. */
	static void callar() {
		silencio();
		pedida = false;
		if (anda) {
			anda = false;
			pos = 0;
			curso.deja();
		}
	}

	private static void silencio() {
		if (suena) {
			suena = false;
			Solista.calla(musico);
		}
	}

	/** La nota que toca ahora o la que viene enseguida: entre las dos, la que tenga más cerca la mano, hasta que llega el momento de salir hacia la otra. @return -1 si no es momento de ninguna */
	private static int toca() {
		int i = van;
		while (i < notas.length && pos > tema.acaba(i) + DESPUES) {
			i++;
		}
		if (i >= notas.length || pos < tema.empieza(i) - ANTES) {
			return -1;
		}
		boolean otra = i + 1 < notas.length && pos >= tema.empieza(i + 1) - ANTES && (pos > Math.min(tema.acaba(i), tema.empieza(i + 1) - SALE) || lejos(i + 1) < lejos(i));
		return otra ? i + 1 : i;
	}

	/** A cuántos semitonos está la mano de esa nota. */
	private static float lejos(int cual) {
		return Math.abs(mano.donde() - notas[cual]);
	}

	/** @param gira lo que el ratón movería la vista, en grados */
	static void mueve(float gira, float dt, boolean pulsa) {
		boolean clic = pulsa && !pulsaba;
		pulsaba = pulsa;
		mano.mueve(-gira / Solista.GRADOS, dt);
		if (!anda) {
			pedida |= clic;
			mano.afina(dt, -1);
			mano.corrige(-1, dt, DESPACIO);
			if (dedo != null) {
				dedo.ve(mano.donde(), false, dt);
			}
			if (pedida && TemaAbierto.de(tema).audio() != null) {
				empezar();
			}
			return;
		}
		gastado &= pulsa;
		tocado |= pulsa && !gastado;
		float antes = pos;
		pos = curso.avanza(dt);
		contar();
		if (!anda) {
			return;
		}
		int cual = toca(), llama = cual < 0 && van < notas.length && tema.empieza(van) - pos < LLEGA ? van : cual;
		if (llama >= 0 && lejos(llama) <= cerca) {
			mano.atrae(notas[llama], dt, LLAMA);
		} else {
			mano.afina(dt, -1);
		}
		boolean bien = cual >= 0 && lejos(cual) <= cerca;
		mano.corrige(bien ? notas[cual] : -1, dt, bien ? Math.clamp(DESLIZA * (tema.acaba(cual) - tema.empieza(cual)) / 1000, DEPRISA, DESPACIO) : DESPACIO);
		if (dedo != null && !bien) {
			dedo.ve(mano.donde(), suena, dt);
		} else if (dedo != null) {
			// La siguiente, justo a su hora: hasta entonces sigue la que suena.
			dedo.pon(suena && pos < tema.empieza(cual) - TECLA ? dedo.nota() : notas[cual], mano.donde(), dt);
		}
		if (bien && cual != tocada) {
			// La misma nota otra vez, sin soltar: el instrumento las separa solo.
			repite = suena && !tema.grabada() && tocada >= 0 && notas[tocada] == notas[cual];
			tocada = cual;
		}
		repite &= pulsa && bien && pos < tema.empieza(cual);
		if (!pulsa || gastado) {
			silencio();
			sonaba = false;
		} else if (cual < 0 && sonaba || repite) {
			// Ha tocado la nota hasta el final y aún no ha soltado: se queda callada hasta la siguiente.
			silencio();
		} else {
			if (bien != sonaba && bien) {
				Partitura.salpica(altura());
			}
			sonaba |= bien;
			musico = Orquesta.yo(timbre);
			Solista.suene(musico, dedo != null ? dedo.nota() : tema.parte() == Tema.Parte.RITMO ? bien ? notas[cual] : mano.nota() : mano.suena(), Solista.fuerza());
			suena = true;
			if (bien) {
				for (int k = Math.round(antes) / MARCA; k <= Math.round(pos) / MARCA && k < marcas.length; k++) {
					marcas[k] = true;
				}
			}
		}
	}

	/** Las que ya han pasado, acertadas o no; y el final. */
	private static void contar() {
		while (van < notas.length && pos > tema.acaba(van) + DESPUES) {
			int suenan = 0;
			for (int k = tema.empieza(van) / MARCA; k <= tema.acaba(van) / MARCA; k++) {
				suenan += marcas[k] ? MARCA : 0;
			}
			if (suenan >= Math.min(BASTA, PARTE * (tema.acaba(van) - tema.empieza(van)))) {
				aciertos++;
				falladas = 0;
			} else {
				falladas = suenan > 0 || tocado ? 0 : falladas + 1;
			}
			tocado = false;
			van++;
		}
		if (falladas >= SE_DEJA) {
			callar();
		} else if (pos >= tema.dura()) {
			silencio();
			anda = false;
			acabada = true;
		}
	}

	// ---- Para dibujarlo ----

	static Tema tema() {
		return tema;
	}

	static int[] filas() {
		return filas;
	}

	/** La altura de una de las notas. */
	static int nota(int i) {
		return notas[i];
	}

	/** La primera que no ha pasado. */
	static int van() {
		return van;
	}

	static float pos() {
		return pos;
	}

	/** La altura de lo que suena, y la nota que tiene más cerca la mano. */
	static float altura() {
		return dedo != null ? dedo.luz() : mano.suena();
	}

	static int nota() {
		return dedo != null ? dedo.nota() : mano.nota();
	}

	static boolean anda() {
		return anda;
	}

	static boolean suena() {
		return suena;
	}

	static boolean acabada() {
		return acabada;
	}

	static boolean bien(int marca) {
		return marca >= 0 && marca < marcas.length && marcas[marca];
	}

	static String indicacion() {
		return acabada ? "Haz clic derecho para repetirla, o agáchate y haz clic derecho para elegir otra."
			: !anda ? "Haz clic derecho para empezar la canción."
			: aciertos < 2 ? "Mantén el clic derecho cuando la nota llegue a la luz, y mueve el ratón hasta su altura." : "";
	}

	static String resultado() {
		return resultado(aciertos, notas.length);
	}

	static String resultado(int bien, int todas) {
		return bien == todas ? "Has acertado todas las notas" : "Has acertado " + bien + " de " + todas + " notas";
	}
}
