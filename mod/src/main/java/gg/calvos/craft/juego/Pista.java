package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

/**
 * Lo que se toca de una canción en una guitarra, sacado golpe a golpe de la grabación, en tres niveles: con las notas justas, con las del riff y con los acordes completos.
 * Cada compás son dieciséis partes, y cada parte, una letra: de 1 a 4, qué cuerda de las que llegan hacia el jugador; de «a» a «f», dos a la vez; un guion, que la de antes se sostiene, y un punto, nada.
 */
public final class Pista {
	public static final int CUERDAS = 4, NIVELES = 3, PARTES = 16;
	/** Las parejas: 1 y 2, 2 y 3, 3 y 4, 1 y 3, 2 y 4, y 1 y 4. */
	private static final int[] PAREJAS = {0b0011, 0b0110, 0b1100, 0b0101, 0b1010, 0b1001};
	/** Lo que se acorta una nota sostenida, para que haya tiempo de llegar a la siguiente, en partes de compás. */
	private static final float AIRE = .35F;

	/** @param empieza en milésimas, desde el principio de la canción; @param dura lo que se sostiene, o 0 si es un golpe; @param cuerdas una por bit */
	public record Nota(float empieza, float dura, int cuerdas) {
		public int cuantas() {
			return Integer.bitCount(this.cuerdas);
		}

		public boolean lleva(int cuerda) {
			return (this.cuerdas & 1 << cuerda) != 0;
		}
	}

	private static final Set<String> GUITARRAS = Set.of("guitarra", "electrica");

	/** Por canción ({@link Tema}). */
	private static final Map<String, Pista> TODAS = new ConcurrentHashMap<>(Map.of(
		"malaleche", new Pista(4619, 2307.69F,
			"riff cae riff sube palma arriba palma otra palma arriba palma sigue largos largos2 largos3 largos4 riff cae riff sube palma vuelta largos3 largos4 queda calla solo1 solo2 solo3 solo4 solo1 solo5 solo6 solo7 riff sube fin cola",
			"riff 1.......2.....2. 1....1..2..3..2. a.1..a..b..c..b.",
			"cae 1.......4...2... 1....1..4.3.2.1. a.1..a..c.e.b.a.",
			"sube 1.......2.....2. 1....1..2.3...2. a.1..a..b.c...b.",
			"palma 1.......1....... 1.1..1..1.1...1. a.1..1..a.1...1.",
			"arriba 1...2...4---3... 1...2.1.4---3.2. a...2.1.e---3.2.",
			"otra 1...2...4---3... 1...2.3.4---3.2. a...2.3.e---3.2.",
			"sigue 1...2...3...2... 1...1.2.3.4.3.2. a...1.2.d.e.d.2.",
			"vuelta 1.......3...3... 1....1..3.4.3.1. a.1..a..b.c.b.a.",
			"largos 1---....1--3---- 1---2---1--3---- a---b---a--c----",
			"largos2 1---....4--3---- 1---2---4--3--1- a---b---c--e--a-",
			"largos3 4---....3--4---- 4---4---3--4---- c---c---b--c----",
			"largos4 1---....4--4---- 1---2---4--4---- a---b---c--c----",
			"queda 1--------------- 1--------------- a---------------",
			"calla ----------...... ----------...... ----------......",
			"solo1 4---3...3---2... 4---3.2.3---2.1. c---3.2.b---2.1.",
			"solo2 2-----..2...4... 2-----1.2.3.4.2. b-----1.2.3.c.2.",
			"solo3 3---2...4---3--- 3---2.1.4---3--- b---2.1.c---b---",
			"solo4 3-------2...2... 3-------2.3.2.1. b-------2.3.2.1.",
			"solo5 1---2...4---3... 1---2.1.4---3.2. d---2.1.e---3.2.",
			"solo6 4-----..2...2... 4-----3.2.3.2.1. e-----3.2.3.2.1.",
			"solo7 1...3---4------- 1.2.3---4------- 1.2.b---c-------",
			"fin 1---1---1------- 1---1---1------- a---a---a-------",
			"cola ------------.... ------------.... ------------....")));

	/** En milésimas: cuándo empieza el primer compás y cuánto dura cada uno. Y los pulsos que lleva. */
	public final float empieza, compas;
	public final int pulsos;
	private final List<List<List<Nota>>> niveles = new ArrayList<>();
	private final int compases;

	/**
	 * @param partitura los compases, uno detrás de otro, separados por espacios: cada uno es la clave de un dibujo
	 * @param dibujos cada uno, «clave fácil normal completo»
	 */
	Pista(float empieza, float compas, String partitura, String... dibujos) {
		this.empieza = empieza;
		this.compas = compas;
		this.pulsos = 4;
		String[] orden = partitura.split(" ");
		this.compases = orden.length;
		for (int nivel = 0; nivel < NIVELES; nivel++) {
			StringBuilder todo = new StringBuilder();
			for (String clave : orden) {
				todo.append(dibujo(clave, nivel, dibujos));
			}
			this.niveles.add(this.leer(todo));
		}
	}

	/**
	 * La de una canción de la que solo se conocen las notas. Cada nota va siempre por la misma cuerda mientras no aparezcan más de cuatro distintas, y la melodía que sube va hacia la derecha.
	 * Con las notas justas se quedan las que caen en el pulso y las largas; después entran las de medio pulso y, al final, las demás.
	 */
	private Pista(Tema t, Acompanamiento a) {
		this.empieza = a.empieza;
		this.compas = a.compas;
		this.pulsos = a.pulsos;
		this.compases = a.compases();
		float pulso = this.compas / this.pulsos;
		int[] cuerda = cuerdas(t, pulso);
		for (int nivel = 0; nivel < NIVELES; nivel++) {
			List<Integer> van = sacar(t, this.empieza, pulso, Math.max(JUNTAS[nivel], pulso * PARTE[nivel]));
			List<List<Nota>> l = new ArrayList<>();
			for (int i = 0; i < this.compases; i++) {
				l.add(new ArrayList<>());
			}
			for (int k = 0; k < van.size(); k++) {
				int i = van.get(k), c = 1 << cuerda[i];
				float hasta = k + 1 < van.size() ? t.empieza(van.get(k + 1)) - AIRE * pulso / 2 : Float.MAX_VALUE, dura = Math.min(t.acaba(i), hasta) - t.empieza(i);
				boolean larga = dura >= .9F * pulso;
				if (nivel == NIVELES - 1 && larga && peso(t, i, this.empieza, pulso) >= 3) {
					c |= 1 << (cuerda[i] + 1 < CUERDAS ? cuerda[i] + 1 : cuerda[i] - 1);
				}
				l.get(Math.clamp((int) Math.floor((t.empieza(i) - this.empieza + 20) / this.compas), 0, this.compases - 1)).add(new Nota(t.empieza(i), larga ? dura : 0, c));
			}
			this.niveles.add(l);
		}
	}

	/** Lo mínimo entre dos notas en cada nivel, en milésimas y en partes de un pulso. */
	private static final int[] JUNTAS = {330, 190, 105};
	private static final float[] PARTE = {.95F, .47F, .2F};

	/** Lo que pesa una nota: las del pulso, más que las de entre medias, y las largas, más que las cortas. */
	private static float peso(Tema t, int i, float empieza, float pulso) {
		float va = (t.empieza(i) - empieza) / pulso, lejos = Math.abs(va - Math.round(va)), medio = Math.abs(2 * va - Math.round(2 * va)) / 2;
		return (lejos < .08F ? 3 : medio < .08F ? 1.5F : 0) + Math.min(2, (t.acaba(i) - t.empieza(i)) / pulso);
	}

	/** Las que se quedan, en su orden: primero las que más pesan, y de las demás, las que no caen demasiado cerca. */
	private static List<Integer> sacar(Tema t, float empieza, float pulso, float juntas) {
		List<Integer> todas = new ArrayList<>(IntStream.range(0, t.cuantas()).boxed().toList()), van = new ArrayList<>();
		todas.sort(Comparator.comparing(i -> -peso(t, i, empieza, pulso)));
		for (int i : todas) {
			if (van.stream().noneMatch(k -> Math.abs(t.empieza(k) - t.empieza(i)) < juntas - 12)) {
				van.add(i);
			}
		}
		van.sort(null);
		return van;
	}

	private static int[] cuerdas(Tema t, float pulso) {
		int[] cuerda = new int[t.cuantas()];
		for (int i = 0, j; i < cuerda.length; i = j) {
			TreeSet<Integer> suenan = new TreeSet<>();
			for (j = i; j < cuerda.length && (suenan.size() < CUERDAS || suenan.contains(t.nota(j))) && (j == i || t.empieza(j) - t.acaba(j - 1) < 1.5F * pulso); j++) {
				suenan.add(t.nota(j));
			}
			int libres = CUERDAS - suenan.size(), primera = suenan.headSet(t.nota(i)).size();
			int desde = i == 0 ? libres / 2 : Math.clamp(cuerda[i - 1] + Integer.signum(t.nota(i) - t.nota(i - 1)) - primera, 0, libres);
			for (int k = i; k < j; k++) {
				cuerda[k] = desde + suenan.headSet(t.nota(k)).size();
			}
		}
		return cuerda;
	}

	/** @return null si esa canción no tiene */
	public static Pista de(Tema t) {
		return t == null || t.acordes() || !t.grabada() || t.instrumentos().stream().noneMatch(GUITARRAS::contains) ? null : TODAS.computeIfAbsent(t.clave(), c -> Acompanamiento.de(c) == null ? null : new Pista(t, Acompanamiento.de(c)));
	}

	private static String dibujo(String clave, int nivel, String... dibujos) {
		for (String d : dibujos) {
			String[] p = d.split(" ");
			if (p[0].equals(clave)) {
				String suyo = p[1 + nivel];
				if (suyo.length() != PARTES) {
					throw new IllegalArgumentException("El dibujo " + clave + " no tiene " + PARTES + " partes: " + suyo);
				}
				return suyo;
			}
		}
		throw new IllegalArgumentException("No hay ningún dibujo " + clave);
	}

	private List<List<Nota>> leer(CharSequence todo) {
		List<List<Nota>> l = new ArrayList<>();
		float parte = this.compas / PARTES;
		for (int i = 0; i < todo.length(); i++) {
			if (i % PARTES == 0) {
				l.add(new ArrayList<>());
			}
			char c = todo.charAt(i);
			if (c == '.' || c == '-') {
				continue;
			}
			int sigue = i + 1;
			while (sigue < todo.length() && todo.charAt(sigue) == '-') {
				sigue++;
			}
			float dura = sigue == i + 1 ? 0 : (sigue - i - (sigue < todo.length() && todo.charAt(sigue) != '.' ? AIRE : 0)) * parte;
			l.getLast().add(new Nota(this.empieza + i * parte, dura, c >= 'a' ? PAREJAS[c - 'a'] : 1 << c - '1'));
		}
		return l;
	}

	public int compases() {
		return this.compases;
	}

	/** Las notas que empiezan en ese compás. @param nivel de 0, el más fácil, a 2 */
	public List<Nota> notas(int nivel, int compas) {
		return compas < 0 || compas >= this.compases ? List.of() : this.niveles.get(nivel).get(compas);
	}

	/** Cuándo empieza ese compás, en milésimas. */
	public float cuando(int compas) {
		return this.empieza + compas * this.compas;
	}
}
