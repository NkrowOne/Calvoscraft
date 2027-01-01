package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Iman;
import gg.calvos.craft.musica.Instrumento;
import java.util.Arrays;

/**
 * Tocar una canción con su base ({@link Tema}). Sigue su curso sin esperar a nadie: cada nota llega a la luz cuando le toca, y suena si se mantiene el clic con la mano
 * cerca de su altura. Está pensado para quien no ha tocado nunca: la nota que toca atrae a la mano, y entrar un poco antes o un poco después también vale.
 * Lo que se ve, en {@link Partitura}.
 */
final class Actuacion {
	/** Cuántos grados giraría la vista con lo que hay que mover el ratón para subir una fila, y a cuántas filas de la nota se sigue acertando. */
	private static final float GRADOS = 10, CERCA = 1.35F;
	/** En milésimas: cuánto antes se puede entrar en una nota, y cuánto tarda en darse por terminada. */
	private static final int ANTES = 200, DESPUES = 60;
	/** Lo que atrae a la mano la nota que viene, por segundo, y desde cuándo. */
	private static final float LLAMA = 3.2F;
	private static final int LLEGA = 450;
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
	private static int[] filas = {}, fila = {};
	private static Iman iman;
	private static float mano, lugar, pos;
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
		fila = new int[cual.cuantas()];
		for (int i = 0; i < fila.length; i++) {
			fila[i] = Arrays.binarySearch(filas, cual.nota(i) - baja);
		}
		iman = new Iman(filas);
		mano = lugar = fila[0];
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
		iman = new Iman(filas);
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

	/** La nota que toca ahora o la que viene enseguida: entre las dos, la que tenga más cerca la mano. @return -1 si no es momento de ninguna */
	private static int toca() {
		int i = van;
		while (i < fila.length && pos > tema.acaba(i) + DESPUES) {
			i++;
		}
		if (i >= fila.length || pos < tema.empieza(i) - ANTES) {
			return -1;
		}
		boolean otra = i + 1 < fila.length && pos >= tema.empieza(i + 1) - ANTES && (pos > tema.acaba(i) || Math.abs(mano - fila[i + 1]) < Math.abs(mano - fila[i]));
		return otra ? i + 1 : i;
	}

	/** @param gira lo que el ratón movería la vista, en grados */
	static void mueve(float gira, float dt, boolean pulsa) {
		boolean clic = pulsa && !pulsaba;
		pulsaba = pulsa;
		if (!anda) {
			pedida |= clic;
			mano = Math.clamp(mano - gira / GRADOS, -.45F, filas.length - .55F);
			lugar = mano;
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
		mano = Math.clamp(mano - gira / GRADOS, -.45F, filas.length - .55F);
		int cual = toca(), suya = cual < 0 ? -1 : fila[cual];
		if (cual >= 0 || van < fila.length && tema.empieza(van) - pos < LLEGA) {
			int meta = cual >= 0 ? suya : fila[van];
			mano += Math.abs(meta - mano) < CERCA ? (meta - mano) * Math.min(1, dt * LLAMA) : 0;
		}
		boolean bien = suya >= 0 && Math.abs(mano - suya) <= CERCA;
		iman.mueve(mano, dt, pulsa, suya);
		if (bien && cual != tocada) {
			// La misma nota otra vez, sin soltar: el instrumento las separa solo.
			repite = suena && !tema.grabada() && tocada >= 0 && fila[tocada] == suya;
			tocada = cual;
		}
		repite &= pulsa && bien && pos < tema.empieza(cual);
		float meta = mano;
		if (!pulsa || gastado) {
			silencio();
			sonaba = false;
		} else if (suya < 0 && sonaba || repite) {
			// Ha tocado la nota hasta el final y aún no ha soltado: se queda callada hasta la siguiente.
			silencio();
		} else {
			if (bien != sonaba && bien) {
				Partitura.salpica(lugar);
			}
			sonaba |= bien;
			musico = Orquesta.yo(timbre);
			meta = bien ? suya + (mano - suya) * .2F : iman.lugar();
			Solista.suene(musico, bien ? filas[suya] : iman.nota(), Solista.fuerza(), bien ? 0 : iman.dobla());
			suena = true;
			if (bien) {
				for (int k = Math.round(antes) / MARCA; k <= Math.round(pos) / MARCA && k < marcas.length; k++) {
					marcas[k] = true;
				}
			}
		}
		lugar += (meta - lugar) * Math.min(1, dt * 28);
	}

	/** Las que ya han pasado, acertadas o no; y el final. */
	private static void contar() {
		while (van < fila.length && pos > tema.acaba(van) + DESPUES) {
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

	static int fila(int i) {
		return fila[i];
	}

	/** La primera que no ha pasado. */
	static int van() {
		return van;
	}

	static float pos() {
		return pos;
	}

	static float lugar() {
		return lugar;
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
		return resultado(aciertos, fila.length);
	}

	static String resultado(int bien, int todas) {
		return bien == todas ? "Has acertado todas las notas" : "Has acertado " + bien + " de " + todas + " notas";
	}
}
