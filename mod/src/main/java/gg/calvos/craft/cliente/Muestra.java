package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.Solista.Modo;
import gg.calvos.craft.juego.Acompanamiento;
import gg.calvos.craft.juego.Compas;
import gg.calvos.craft.juego.Cuerdas;
import gg.calvos.craft.juego.Pista;
import gg.calvos.craft.juego.Repertorio.Ritmo;
import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.juego.Timbre;
import gg.calvos.craft.juego.Timbre.Melodia;
import gg.calvos.craft.musica.Percusion;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Lo que se toca en una canción, para enseñarlo en pequeño antes de elegirla ({@link Cancionero}): cuándo llega cada nota, a qué altura y de qué color, lo mismo que se verá al tocarla.
 *
 * @param dura en milésimas; 0, al tocar libre: entonces son las notas o los acordes entre los que se elige, sin tiempo
 * @param dificultad de 1 a 3, o 0 si no tiene
 */
record Muestra(List<Trazo> trazos, float dura, int dificultad) {
	/**
	 * @param cuando y hasta, en milésimas; @param alto y acaba, de 0, abajo, a 1, arriba: donde empieza y donde termina; @param sale y llega, entre cuándo y cuándo pasa de una altura a la otra
	 * @param dice cómo se llama, al tocar libre, o nada
	 */
	record Trazo(float cuando, float hasta, float alto, float acaba, float sale, float llega, int color, int fin, String dice) {
		private Trazo(float cuando, float dura, float alto, int color) {
			this(cuando, cuando + dura, alto, color, color, "");
		}

		private Trazo(float cuando, float hasta, float alto, int color, int fin, String dice) {
			this(cuando, hasta, alto, alto, cuando, hasta, color, fin, dice);
		}
	}

	/** Lo que dura cada tic de lo que está escrito en tics, y desde qué silencio ya no cuenta para saber lo deprisa que va, en milésimas. */
	private static final int TIC = 50, SILENCIO = 2000;
	/** Las notas por segundo desde las que una canción ya no es fácil, y desde las que es difícil. Si la música espera a quien toca, cuentan menos. */
	private static final float MEDIA = 1.9F, DIFICIL = 3.3F, ESPERA = .6F;

	static Muestra de(Timbre t, Modo m) {
		List<Trazo> l = m.tema() != null ? delTema(t, m) : m.melodia() != null ? melodia(m.melodia(), t.desde()) : m.pieza() != null ? pieza(m.pieza()) : m.ritmo() != null ? golpes(m.ritmo(), t) : List.of();
		if (l.isEmpty()) {
			return new Muestra(m.serie() != null ? acordes(m.serie()) : m.escala() != null ? escala(m.escala().notas(), t.desde()) : List.of(), 0, 0);
		}
		l = l.stream().sorted(Comparator.comparingDouble(Trazo::cuando)).toList();
		return new Muestra(l, (float) l.stream().mapToDouble(Trazo::hasta).max().orElse(0), dificultad(l, Solista.ritmo(m) == Ritmo.TUYO));
	}

	private static int dificultad(List<Trazo> l, boolean espera) {
		float suma = 0, antes = l.getFirst().cuando;
		int van = 0;
		for (Trazo t : l) {
			float pasa = t.cuando - antes;
			antes = t.cuando;
			// Las que van a la vez son una.
			if (pasa > 30 && pasa < SILENCIO) {
				suma += pasa;
				van++;
			}
		}
		float deprisa = van == 0 ? 0 : 1000 * van / suma * (espera ? ESPERA : 1);
		return deprisa < MEDIA ? 1 : deprisa < DIFICIL ? 2 : 3;
	}

	private static List<Trazo> delTema(Timbre t, Modo m) {
		Tema cual = m.tema();
		if (m.rasguea()) {
			return Acompanamiento.de(cual).golpes().stream().map(g -> new Trazo(g.cuando(), 0, Cordaje.alto(g.acorde()) + (g.baja() ? -.04F : .04F), Luces.color(Cordaje.alto(g.acorde())))).toList();
		}
		if (cual.golpes()) {
			List<Trazo> l = new ArrayList<>();
			IntStream.range(0, cual.cuantas()).forEach(i -> golpe(l, cual.empieza(i), Golpeo.dura(t, cual, i), (byte) (cual.nota(i) & Tema.FUERTE - 1)));
			return l;
		}
		Pista pista = Pista.de(cual);
		if (pista != null) {
			List<Trazo> l = new ArrayList<>();
			for (int i = 0; i < pista.compases(); i++) {
				for (Pista.Nota n : pista.notas(0, i)) {
					IntStream.range(0, Pista.CUERDAS).filter(n::lleva).forEach(c -> l.add(new Trazo(n.empieza(), n.dura(), c / (Pista.CUERDAS - 1F), Mastil.COLORES[c])));
				}
			}
			return l;
		}
		int[] filas = cual.filas();
		float grave = filas[0], cabe = Math.max(1, filas[filas.length - 1] - grave);
		return IntStream.range(0, cual.cuantas()).mapToObj(i -> {
			float alto = (cual.altura(i, cual.empieza(i)) - grave) / cabe, acaba = (cual.altura(i, cual.acaba(i)) - grave) / cabe;
			int k = cual.curva(i, 0, cual.dura());
			return new Trazo(cual.empieza(i), cual.acaba(i), alto, acaba, k < 0 ? 0 : cual.sale(k), k < 0 ? 0 : cual.llega(k), Luces.color(alto), Luces.color(acaba), "");
		}).toList();
	}

	private static List<Trazo> melodia(Melodia m, int desde) {
		int[] p = m.pasos(), notas = IntStream.iterate(0, i -> i < p.length, i -> i + 2).map(i -> p[i]).filter(n -> n != Timbre.SILENCIO).toArray();
		int grave = Arrays.stream(notas).min().orElse(0);
		float cabe = Math.max(1, Arrays.stream(notas).max().orElse(1) - grave), van = 0;
		List<Trazo> l = new ArrayList<>();
		for (int i = 0; i < p.length; i += 2) {
			if (p[i] != Timbre.SILENCIO) {
				l.add(new Trazo(van, p[i + 1] * TIC - 30, (p[i] - grave) / cabe, Luces.color((p[i] - grave) / cabe)));
			}
			van += p[i + 1] * TIC;
		}
		return l;
	}

	/** De lo que se pulsa a la vez, la más aguda: es la que se canta. */
	private static List<Trazo> pieza(Cuerdas.Pieza cual) {
		List<Trazo> l = new ArrayList<>();
		float van = 0;
		for (Cuerdas.Paso paso : cual.pasos()) {
			int[] trastes = paso.trastes();
			int alta = IntStream.range(0, trastes.length).filter(c -> trastes[c] != Cuerdas.MUDA).map(c -> Cuerdas.nota(c, trastes[c])).max().orElse(-1);
			if (alta >= 0) {
				float alto = Math.clamp((alta - 40) / 40F, 0, 1);
				l.add(new Trazo(van, 0, alto, Luces.color(alto)));
			}
			van += paso.dura() * TIC;
		}
		return l;
	}

	private static List<Trazo> golpes(Compas.Ritmo r, Timbre t) {
		List<Trazo> l = new ArrayList<>();
		float van = 0;
		for (Compas.Golpe g : r.golpes()) {
			golpe(l, van, g.que() == Percusion.REDOBLE || t.clave().equals("silbato") ? g.suena() * TIC : 0, g.que());
			van += g.dura() * TIC;
		}
		return l;
	}

	private static void golpe(List<Trazo> l, float cuando, float dura, byte que) {
		for (float lado : que == Percusion.AMBOS ? new float[] {-1, 1} : new float[] {Vaiven.lado(que)}) {
			l.add(new Trazo(cuando, dura, .5F - .36F * lado, Vaiven.color(que)));
		}
	}

	private static List<Trazo> acordes(Cuerdas.Serie s) {
		return s.acordes().stream().map(a -> new Trazo(0, 0, Cordaje.alto(a), Luces.color(Cordaje.alto(a)), 0, a.nombre())).toList();
	}

	/** Las de una octava, desde la primera que tiene la escala. */
	private static List<Trazo> escala(int[] notas, int desde) {
		List<Trazo> l = new ArrayList<>();
		int antes = -1, sube = 0;
		for (int i = 0; i < notas.length; i++) {
			sube += notas[i] < antes ? 12 : 0;
			antes = notas[i];
			float alto = i / Math.max(1F, notas.length - 1);
			l.add(new Trazo(0, 0, alto, Luces.color(alto), 0, Timbre.nombre(desde + notas[i] + sube)));
		}
		return l;
	}
}
