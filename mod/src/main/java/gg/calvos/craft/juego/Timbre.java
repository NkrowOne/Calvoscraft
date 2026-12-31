package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Los instrumentos que se tocan nota a nota. Lo usan el servidor y el juego de cada jugador. Las notas van como en MIDI: 60 es el do central.
 * Con el modpack, su sonido se calcula al momento (musica/ y cliente/Orquesta). Sin él, y en Bedrock, son grabaciones de esas mismas voces, «instrumento.CLAVE_ZONA»
 * y una letra: a y b, con dos ataques distintos; l, ligada, que empieza sin ataque; y c, la sala al soltar. Las teclas solo tienen la a.
 *
 * @param grave y aguda, entre cuáles se puede tocar
 * @param zonas las que están grabadas; las demás salen de la más cercana, a dos semitonos como mucho
 * @param escalas entre las que se elige al tocar libre
 * @param melodias las que se pueden seguir, y las que suenan solas al agacharse sin el modpack
 */
public record Timbre(String clave, Manera manera, int grave, int aguda, List<Integer> zonas, List<Escala> escalas, List<Melodia> melodias) {
	/** Cómo se toca: soplando y moviendo el ratón, o con teclas. */
	public enum Manera { SOPLO, TECLAS }

	/** El do desde el que se cuentan las melodías, y lo que va en ellas en lugar de una nota cuando no suena ninguna. */
	public static final int DO = 60, SILENCIO = -99;
	private static final String[] NOMBRES = {"Do", "Do♯", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si"};

	/** @param notas de la octava, desde el do */
	public record Escala(String nombre, int... notas) {
		public static final Escala MAYOR = new Escala("Escala de do", 0, 2, 4, 5, 7, 9, 11);
		public static final Escala BLUES = new Escala("Escala de blues", 0, 3, 5, 6, 7, 10);

		/** Las que caben entre esas dos. */
		public int[] entre(int grave, int aguda) {
			return IntStream.rangeClosed(grave, aguda).filter(n -> Arrays.stream(this.notas).anyMatch(g -> g == Math.floorMod(n, 12))).toArray();
		}
	}

	private static final Map<String, Timbre> TODOS = Map.of(
		"trompeta", new Timbre("trompeta", Manera.SOPLO, 55, 79, List.of(56, 59, 62, 65, 68, 71, 74, 77), List.of(Escala.MAYOR, Escala.BLUES), List.of(
			new Melodia("Himno de la alegría", 4, 10, 4, 10, 5, 10, 7, 10, 7, 10, 5, 10, 4, 10, 2, 10, 0, 10, 0, 10, 2, 10, 4, 10, 4, 15, 2, 5, 2, 20, 4, 10, 4, 10, 5, 10, 7, 10, 7, 10, 5, 10, 4, 10, 2, 10, 0, 10, 0, 10, 2, 10, 4, 10, 2, 15, 0, 5, 0, 20),
			new Melodia("When the Saints Go Marching In", 0, 7, 4, 7, 5, 7, 7, 28, SILENCIO, 7, 0, 7, 4, 7, 5, 7, 7, 28, SILENCIO, 7, 0, 7, 4, 7, 5, 7, 7, 14, 4, 14, 0, 14, 4, 14, 2, 28, SILENCIO, 7, 4, 7, 4, 7, 2, 7, 0, 21, 0, 7, 4, 14, 7, 14, 7, 7, 5, 28, SILENCIO, 7, 4, 7, 5, 7, 7, 14, 4, 14, 0, 14, 2, 14, 0, 32),
			new Melodia("Toque de diana", 7, 4, 12, 3, 12, 3, 12, 6, 7, 4, 12, 3, 12, 3, 12, 6, 7, 4, 12, 4, 16, 4, 19, 8, 16, 4, 12, 4, 16, 4, 12, 4, 7, 12)
		)),
		"piano", new Timbre("piano", Manera.TECLAS, 36, 96, List.of(38, 42, 46, 50, 54, 58, 62, 66, 70, 74, 78), List.of(Escala.MAYOR), Piezas.PIANO)
	);

	/**
	 * @param pasos parejas de semitono desde el do central, o SILENCIO, y los tics que dura
	 * @param otra lo que acompaña, de tres en tres: en qué tic empieza, el semitono y los tics que dura; o PEDAL y SIN_PEDAL en lugar del semitono
	 */
	public record Melodia(String nombre, String autor, int[] pasos, int[] otra) {
		public static final int PEDAL = -98, SIN_PEDAL = -97;

		Melodia(String nombre, int... pasos) {
			this(nombre, "", pasos, new int[0]);
		}
	}

	/** @return null si no se toca nota a nota */
	public static Timbre de(String clave) {
		return TODOS.get(clave);
	}

	public static String nombre(int nota) {
		return NOMBRES[Math.floorMod(nota, 12)];
	}

	/** Entre cuáles elige quien toca sin el modpack, según la altura a la que mira. */
	int[] aLaVista() {
		return this.escalas.getFirst().entre(Math.max(this.grave, 55), Math.min(this.aguda, 79));
	}

	private int zona(int n) {
		return this.zonas.stream().min((a, b) -> Math.abs(a - n) - Math.abs(b - n)).orElseThrow();
	}

	/** @param letra a, b, l o c */
	public String sonido(int n, char letra) {
		return "instrumento." + this.clave + "_" + this.zona(n) + (this.manera == Manera.TECLAS ? 'a' : letra);
	}

	/** Cuánto se acelera la grabación para dar esa nota. */
	public float tono(int n) {
		return (float) Math.pow(2, (n - this.zona(n)) / 12.0);
	}

	/** Si lo que llega tiene sentido. */
	public boolean vale(Gesto g) {
		return switch (g.que()) {
			case Instrumento.CALLA, Instrumento.PEDAL -> true;
			case Instrumento.NOTA, Instrumento.SUELTA -> g.n() >= this.grave && g.n() <= this.aguda && g.fuerza() >= 0;
			default -> false;
		};
	}
}
