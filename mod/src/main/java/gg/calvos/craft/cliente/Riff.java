package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Pista;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.musica.Instrumento;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tocar una canción con la guitarra ({@link Pista}): las notas vienen hacia el jugador por cuatro cuerdas y, al llegar, se pisan con su número y se pulsan con el clic derecho.
 * La guitarra que suena es la de la grabación: se oye mientras se acierta y, al fallar, calla hasta la siguiente. El tono solo lo mueve el vibrato, agitando el ratón.
 * La dificultad no se elige: empieza con pocas notas, salen más si se aciertan y menos si se fallan. Lo que se ve, en {@link Mastil}.
 */
final class Riff {
	/** En milésimas: lo que se puede separar de su momento para clavarla, para que esté bien y para que valga. */
	private static final int CLAVADA = 45, BIEN = 90, VALE = 145;
	/** Lo que puede tardar el número en llegar después del clic, o al revés, y cuánto antes se ve venir una nota. */
	private static final int JUNTOS = 110;
	static final int SE_VE = 1700;
	/** Las que hay que acertar seguidas en cada nivel para que salgan más, y las que hay que fallar de las últimas ocho para que salgan menos. */
	private static final int[] SUBE = {10, 28};
	private static final int BAJA = 4;
	/** Tras tantas seguidas sin tocar nada, la canción se deja. */
	private static final int SE_DEJA = 12;
	/** Lo que dobla el tono cada grado que se movería la vista, lo que vuelve solo en un segundo y lo más que se aparta, en semitonos. */
	private static final float DOBLA = .085F, VUELVE = 10, LO_MAS = .95F;

	/** Una nota que viene, o que acaba de pasar. */
	static final class Viene {
		final Pista.Nota nota;
		/** null mientras no se sabe; y cuándo se supo, en milésimas de la canción. */
		Puntuacion.Juicio juicio;
		float cuando;
		/** Si se está sosteniendo, si se ha hecho vibrar y hasta dónde ha llegado. */
		boolean sujeta, vibrada;
		float hasta;

		private Viene(Pista.Nota nota) {
			this.nota = nota;
		}

		float fin() {
			return this.nota.empieza() + this.nota.dura();
		}
	}

	private static Timbre timbre;
	private static Tema tema;
	private static Pista pista;
	private static Curso curso;
	private static boolean anda, acabada, pedida, pulsaba, abierta;
	private static float pos, clic = -9999, tira, vibra;
	/** Los números que se están pisando, uno por bit, el último que se ha pisado y los que se han pulsado y soltado entre dos imágenes. */
	private static int pisa, ultimo, rapidos;
	private static boolean clicRapido;
	private static final List<Viene> NOTAS = new ArrayList<>();
	private static int compas, nivel, seguidas, perdidas, memoria;
	/** En qué nivel se quedó cada canción: la próxima vez empieza por ahí. */
	private static final Map<String, Integer> LLEGO = new HashMap<>();

	private Riff() {
	}

	static void elegir(Timbre t, Tema cual) {
		timbre = t;
		tema = cual;
		pista = Pista.de(cual);
		anda = acabada = pedida = abierta = false;
		pulsaba = true;
		pos = 0;
		NOTAS.clear();
		TemaAbierto.de(cual);
		Mastil.cambiar();
	}

	private static void empezar() {
		NOTAS.clear();
		pos = 0;
		compas = seguidas = perdidas = memoria = 0;
		Puntuacion.empezar();
		nivel = LLEGO.getOrDefault(tema.clave(), 0);
		anda = true;
		acabada = pedida = false;
		// Se oye desde el principio: solo calla si se falla.
		abierta = true;
		clic = -9999;
		curso = new Curso(timbre, tema, Solista.APUNTES);
		// Si se une a otros, su parte empieza más adelante.
		pos = curso.oye();
		while (compas < pista.compases() && pista.cuando(compas) < Banda.entra(tema) - JUNTOS) {
			compas++;
		}
		Mastil.cambiar();
		Solista.presentar();
	}

	/** Empieza en cuanto se pueda, sin esperar al clic. */
	static void pedir() {
		pedida = true;
	}

	/** La deja: la base se va apagando. */
	static void callar() {
		cierra();
		pedida = false;
		if (anda) {
			anda = false;
			curso.deja();
			NOTAS.clear();
		}
	}

	private static void cierra() {
		if (abierta && anda) {
			Solista.calla(Orquesta.yo(timbre));
		}
		abierta = false;
	}

	/** Un número que se ha pulsado y soltado entre dos imágenes. */
	static void rapido(int cual) {
		rapidos |= 1 << cual;
	}

	/** Lo mismo con el clic. */
	static void clicRapido() {
		clicRapido = true;
	}

	/** @param pisados los números que están pulsados, uno por bit; @param gira lo que el ratón movería la vista, en grados */
	static void mueve(int pisados, float gira, float dt, boolean pulsa) {
		boolean nuevoClic = pulsa && !pulsaba || clicRapido;
		int nuevos = (pisados | rapidos) & ~pisa;
		pulsaba = pulsa;
		pisa = pisados;
		ultimo = nuevos != 0 ? Integer.highestOneBit(nuevos) : ultimo;
		int valen = pisados | rapidos;
		clicRapido = false;
		rapidos = 0;
		agita(gira, dt);
		if (!anda) {
			pedida |= nuevoClic;
			if (pedida && TemaAbierto.de(tema).audio() != null && !Banda.mejorJuntos(tema)) {
				empezar();
			}
			return;
		}
		curso.avanza(dt);
		pos = curso.oye();
		llenar();
		if (nuevoClic) {
			clic = pos;
		}
		// El clic y el número pueden llegar en cualquier orden. Con el clic mantenido, basta con pisar.
		if (valen != 0 && (nuevoClic || nuevos != 0 && (pulsa || pos - clic < JUNTOS))) {
			intentar(valen, pos - clic < JUNTOS ? clic : pos);
		} else if (clic > 0 && pos - clic >= JUNTOS) {
			falsa();
			clic = -9999;
		}
		sostener(dt, pulsa);
		pasar();
		sonar();
		if (pos >= tema.dura()) {
			acabar();
		}
	}

	/** El vibrato: el ratón tira de la cuerda, que vuelve sola. */
	private static void agita(float gira, float dt) {
		tira = Math.clamp(tira + gira * DOBLA, -LO_MAS, LO_MAS);
		tira -= tira * Math.min(1, dt * VUELVE);
		float ve = Math.min(1, Math.abs(tira) / .3F);
		vibra += (ve - vibra) * Math.min(1, dt * (ve > vibra ? 18 : 3.5F));
	}

	/** Los compases que empiezan a verse, con las notas del nivel que toque. */
	private static void llenar() {
		while (compas < pista.compases() && pista.cuando(compas) < pos + SE_VE + 60) {
			pista.notas(nivel, compas++).stream().filter(n -> n.empieza() >= Banda.pide(tema) - JUNTOS).forEach(n -> NOTAS.add(new Viene(n)));
		}
	}

	/** Si con esos números se pisa. Sobran los que estén a su izquierda, como en una guitarra. */
	private static boolean pisada(Pista.Nota n, int dedos) {
		return n.cuantas() > 1 ? (dedos & n.cuerdas()) == n.cuerdas() : Integer.highestOneBit(dedos) == n.cuerdas() || ultimo == n.cuerdas() && (dedos & ultimo) != 0;
	}

	/** La púa: toca la que esté más cerca de su momento de las que se pisan. */
	private static void intentar(int dedos, float cuando) {
		Viene una = null;
		for (Viene v : NOTAS) {
			float error = Math.abs(cuando - v.nota.empieza());
			if (v.juicio == null && error <= VALE && pisada(v.nota, dedos) && (una == null || error < Math.abs(cuando - una.nota.empieza()))) {
				una = v;
			}
		}
		if (una == null) {
			return;
		}
		clic = -9999;
		float error = Math.abs(cuando - una.nota.empieza());
		juzgar(una, error <= CLAVADA ? Puntuacion.Juicio.CLAVADA : error <= BIEN ? Puntuacion.Juicio.BIEN : Puntuacion.Juicio.JUSTA);
		una.sujeta = una.nota.dura() > 0;
		una.hasta = pos;
		abierta = true;
	}

	/** Ha pulsado sin pisar la que era: suena una cuerda apagada. No resta nada, y aún está a tiempo de acertar. */
	private static void falsa() {
		int cuerda = pisa == 0 ? 0 : Integer.numberOfTrailingZeros(Integer.highestOneBit(pisa));
		Orquesta.yo(timbre).gesto((byte) (Instrumento.CUERDA + cuerda), -1, .6F, 0);
		Solista.APUNTES.apuntar((byte) (Instrumento.CUERDA + cuerda), -1, .6F, 0);
		Mastil.falsa(pisa);
	}

	private static void juzgar(Viene v, Puntuacion.Juicio como) {
		v.juicio = como;
		v.cuando = pos;
		boolean bien = como != Puntuacion.Juicio.FALLADA;
		memoria = (memoria << 1 | (bien ? 0 : 1)) & 0xFF;
		Puntuacion.juzgar(como, 1 + .5F * (v.nota.cuantas() - 1));
		for (int c = 0; c < Pista.CUERDAS; c++) {
			if (v.nota.lleva(c)) {
				Repaso.apunta(v.nota.empieza(), v.nota.dura(), c / (Pista.CUERDAS - 1F), Mastil.COLORES[c], como);
			}
		}
		Banda.suena(bien);
		if (bien) {
			seguidas++;
			perdidas = 0;
			mano(v);
		} else {
			seguidas = 0;
			perdidas++;
		}
		Mastil.juzga(v);
		if (nivel + 1 < Pista.NIVELES && seguidas >= SUBE[nivel]) {
			nivel++;
			seguidas = 0;
			Mastil.sube(nivel);
		} else if (nivel > 0 && Integer.bitCount(memoria) >= BAJA) {
			nivel--;
			memoria = seguidas = 0;
		}
	}

	/** Las manos de su personaje, aquí y donde le vean: la cuerda no suena, porque la guitarra es la grabada. */
	private static void mano(Viene v) {
		int cuerda = Integer.numberOfTrailingZeros(v.nota.cuerdas()), n = nota();
		byte que = (byte) (Instrumento.CUERDA + cuerda);
		Orquesta.yo(timbre).gesto(que, n, 0, 0);
		Solista.APUNTES.apuntar(que, n, 0, 0);
	}

	/** La de la grabación en este momento. */
	private static int nota() {
		int i = 0;
		while (i + 1 < tema.cuantas() && tema.empieza(i + 1) <= pos + 30) {
			i++;
		}
		return tema.nota(i);
	}

	private static void sostener(float dt, boolean pulsa) {
		for (Viene v : NOTAS) {
			if (!v.sujeta) {
				continue;
			}
			if (pos >= v.fin()) {
				v.hasta = v.fin();
				v.sujeta = false;
				if (v.vibrada) {
					Mastil.vibrada();
				}
			} else if (pulsa) {
				v.hasta = pos;
				Puntuacion.sumar(dt * 100 * (1 + vibra));
				v.vibrada |= vibra > .5F;
			} else {
				// La ha soltado antes: se apaga.
				v.sujeta = false;
				if (v.fin() - pos > 300) {
					cierra();
				}
			}
		}
	}

	/** Las que ya no da tiempo a tocar, y las que han dejado de verse. */
	private static void pasar() {
		for (Viene v : NOTAS) {
			if (v.juicio == null && pos > v.nota.empieza() + VALE) {
				juzgar(v, Puntuacion.Juicio.FALLADA);
				cierra();
			}
		}
		NOTAS.removeIf(v -> v.juicio != null && !v.sujeta && pos > v.fin() + 700);
		if (perdidas >= SE_DEJA) {
			callar();
		}
	}

	private static void sonar() {
		if (abierta && anda) {
			Solista.suene(Orquesta.yo(timbre), nota(), vibra > .04F ? tira : 0, .75F);
		}
	}

	private static void acabar() {
		cierra();
		anda = false;
		acabada = true;
		LLEGO.put(tema.clave(), Math.max(0, nivel - (Puntuacion.porcentaje() < 60 ? 1 : 0)));
	}

	// ---- Para dibujarlo ----

	static Tema tema() {
		return tema;
	}

	static Pista pista() {
		return pista;
	}

	static List<Viene> notas() {
		return NOTAS;
	}

	static float pos() {
		return pos;
	}

	static boolean anda() {
		return anda;
	}

	static boolean acabada() {
		return acabada;
	}

	static boolean suena() {
		return abierta && anda;
	}

	static int pisa() {
		return pisa;
	}

	static boolean pulsa() {
		return pulsaba;
	}

	/** Lo que se aparta el tono ahora, en semitonos, y cuánto vibra, de 0 a 1. */
	static float tira() {
		return tira;
	}

	static float vibra() {
		return vibra;
	}
}
