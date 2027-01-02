package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Acompanamiento.Golpe;
import gg.calvos.craft.juego.Acompanamiento;
import gg.calvos.craft.juego.Cuerdas.Acorde;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rasguear una canción: la base y la melodía suenan solas, los acordes cambian solos, y los golpes llegan a la mano a su tiempo. Las cuerdas son las de {@link Rasgueo}: se puede
 * adornar entre golpe y golpe sin perder nada. Como en {@link Riff}, la dificultad no se elige: al principio solo llegan los golpes fuertes. Lo que se ve, en {@link Cordaje}.
 */
final class Acompana {
	/** En milésimas: lo que se puede separar de su momento para clavarlo, para que esté bien y para que valga. Un rasgueo dura más que una nota. */
	private static final int CLAVADO = 55, BIEN = 105, VALE = 165;
	static final int SE_VE = 2000;
	/** Los que hay que acertar seguidos para que lleguen todos, y los que hay que fallar de los últimos ocho para volver a los fuertes. */
	private static final int SUBE = 12, BAJA = 4;
	/** Tras tantos seguidos sin tocar nada, la canción se deja. */
	private static final int SE_DEJA = 12;
	/** Un golpe que se adelanta un poco a su acorde ya es del nuevo, en milésimas. */
	private static final int ADELANTA = 90;

	/** Un golpe que viene, o que acaba de pasar. */
	static final class Viene {
		final Golpe golpe;
		/** null mientras no se sabe; y cuándo se supo, en milésimas de la canción. */
		Puntuacion.Juicio juicio;
		float cuando;

		private Viene(Golpe golpe) {
			this.golpe = golpe;
		}
	}

	private static Timbre timbre;
	private static Tema tema;
	private static Acompanamiento suyo;
	private static Curso curso;
	private static boolean anda, acabada, pedida, todos;
	private static float pos;
	private static int van, seguidos, perdidos, memoria;
	private static final List<Viene> VIENEN = new ArrayList<>();
	/** Si en cada canción llegaban ya todos: la próxima vez empieza igual. */
	private static final Map<String, Boolean> LLEGO = new HashMap<>();

	private Acompana() {
	}

	/** @param cual null si no es una canción */
	static void elegir(Timbre t, Tema cual) {
		timbre = t;
		tema = cual;
		suyo = Acompanamiento.de(cual);
		anda = acabada = pedida = false;
		pos = 0;
		VIENEN.clear();
		if (cual != null) {
			TemaAbierto.de(cual);
		}
	}

	private static void empezar() {
		VIENEN.clear();
		pos = 0;
		van = seguidos = perdidos = memoria = 0;
		Puntuacion.empezar();
		Solista.presentar();
		todos = LLEGO.getOrDefault(tema.clave(), false);
		anda = true;
		acabada = pedida = false;
		curso = new Curso(timbre, tema, Solista.APUNTES);
		// Si se une a otros, su parte empieza más adelante.
		pos = curso.oye();
		while (van < suyo.golpes().size() && suyo.golpes().get(van).cuando() < Banda.entra(tema) - ADELANTA) {
			van++;
		}
	}

	/** Empieza en cuanto se pueda, sin esperar al clic. */
	static void pedir() {
		pedida = true;
	}

	/** La deja: la base se va apagando. */
	static void dejar() {
		pedida = false;
		if (anda) {
			Solista.calla(Orquesta.yo(timbre));
			curso.deja();
			anda = false;
			VIENEN.clear();
		}
	}

	/** @param clic si acaba de pulsar */
	static void mueve(float dt, boolean clic) {
		if (!anda) {
			pedida |= clic;
			if (pedida && TemaAbierto.de(tema).audio() != null && !Banda.mejorJuntos(tema)) {
				empezar();
			}
			return;
		}
		curso.avanza(dt);
		pos = curso.oye();
		for (; van < suyo.golpes().size() && suyo.golpes().get(van).cuando() < pos + SE_VE + 60; van++) {
			if (todos || suyo.golpes().get(van).fuerte()) {
				VIENEN.add(new Viene(suyo.golpes().get(van)));
			}
		}
		for (Viene v : VIENEN) {
			if (v.juicio == null && pos > v.golpe.cuando() + VALE) {
				juzgar(v, Puntuacion.Juicio.FALLADA);
			}
		}
		VIENEN.removeIf(v -> v.juicio != null && pos > v.golpe.cuando() + 700);
		if (perdidos >= SE_DEJA) {
			dejar();
			return;
		}
		// La melodía se oye siempre: la lleva la grabación.
		Solista.suene(Orquesta.yo(timbre), tema.nota(nota()), 0, .75F);
		if (pos >= tema.dura()) {
			Solista.calla(Orquesta.yo(timbre));
			anda = false;
			acabada = true;
			LLEGO.put(tema.clave(), todos && Puntuacion.porcentaje() >= 60);
		}
	}

	private static int nota() {
		int i = 0;
		while (i + 1 < tema.cuantas() && tema.empieza(i + 1) <= pos + 30) {
			i++;
		}
		return i;
	}

	/** La mano acaba de cruzar las cuerdas de en medio. Si no venía ninguno, es un adorno y no cuenta. */
	static void golpe() {
		if (!anda) {
			return;
		}
		Viene una = null;
		for (Viene v : VIENEN) {
			float error = Math.abs(pos - v.golpe.cuando());
			if (v.juicio == null && error <= VALE && (una == null || error < Math.abs(pos - una.golpe.cuando()))) {
				una = v;
			}
		}
		if (una != null) {
			float error = Math.abs(pos - una.golpe.cuando());
			juzgar(una, error <= CLAVADO ? Puntuacion.Juicio.CLAVADA : error <= BIEN ? Puntuacion.Juicio.BIEN : Puntuacion.Juicio.JUSTA);
		}
	}

	private static void juzgar(Viene v, Puntuacion.Juicio como) {
		v.juicio = como;
		v.cuando = pos;
		boolean bien = como != Puntuacion.Juicio.FALLADA;
		memoria = (memoria << 1 | (bien ? 0 : 1)) & 0xFF;
		Puntuacion.juzgar(como, v.golpe.fuerte() ? 1.2F : 1);
		float alto = Cordaje.alto(v.golpe.acorde());
		Repaso.apunta(v.golpe.cuando(), 0, alto + (v.golpe.baja() ? -.04F : .04F), Luces.color(alto), como);
		Banda.suena(bien);
		seguidos = bien ? seguidos + 1 : 0;
		perdidos = bien ? 0 : perdidos + 1;
		if (bien) {
			Plano.golpe(como == Puntuacion.Juicio.CLAVADA ? .5F : .25F);
		}
		if (!todos && seguidos >= SUBE) {
			todos = true;
			Puntuacion.avisar("¡Ahora, todos los golpes!");
			Plano.fuego(10);
		} else if (todos && Integer.bitCount(memoria) >= BAJA) {
			todos = false;
			memoria = 0;
		}
	}

	static Acorde acorde() {
		return suyo.acorde(anda ? pos + ADELANTA : 0);
	}

	// ---- Para dibujarlo ----

	static boolean anda() {
		return anda;
	}

	static boolean acabada() {
		return acabada;
	}

	static float pos() {
		return pos;
	}

	static Acompanamiento suyo() {
		return suyo;
	}

	static List<Viene> vienen() {
		return VIENEN;
	}
}
