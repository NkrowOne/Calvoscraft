package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Acordeon;
import gg.calvos.craft.musica.Bajos;
import gg.calvos.craft.musica.Bajos.Baile;
import gg.calvos.craft.musica.Guitarra;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import gg.calvos.craft.musica.Sintetizador;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Los instrumentos que se tocan nota a nota. Lo usan el servidor y el juego de cada jugador. Las notas van como en MIDI: 60 es el do central.
 * Con el modpack, su sonido se calcula al momento (musica/ y cliente/Orquesta). Sin él, y en Bedrock, son grabaciones de esas mismas voces, «instrumento.CLAVE_ZONA»
 * y una letra: a y b, con dos ataques distintos; l y m, las que siguen sin soltar a otra más grave y a otra más aguda; y c, la sala al soltar. Las teclas solo tienen la a.
 * En la percusión, la nota es el golpe ({@link Percusion}), y sus grabaciones son «instrumento.CLAVE_GOLPE» con la a o la b.
 * En el acordeón, las notas por debajo de BOTONES son los de la mano izquierda ({@link Acordeon}): cada uno tiene la suya, con la a.
 *
 * @param grave y aguda, entre cuáles se puede tocar
 * @param zonas las que están grabadas; las demás salen de la más cercana, a dos semitonos como mucho. En la gaita están todas: si no, el roncón cambiaría de altura
 * @param escalas entre las que se elige al tocar libre
 * @param melodias las que se pueden seguir, y las que suenan solas al agacharse sin el modpack
 */
public record Timbre(String clave, Manera manera, int grave, int aguda, List<Integer> zonas, List<Escala> escalas, List<Melodia> melodias) {
	/** Cómo se toca: soplando y moviendo el ratón, con teclas, rasgueando cuerdas ({@link Cuerdas}) o a golpes ({@link Compas}). */
	public enum Manera { SOPLO, TECLAS, CUERDAS, GOLPES }

	/** El do desde el que se cuentan las melodías, salvo en los graves ({@link #desde}), y lo que va en ellas en lugar de una nota cuando no suena ninguna. */
	public static final int DO = 60, SILENCIO = -99;
	/** Lo que una canción puede pasarse, por arriba o por abajo, de lo que llega un instrumento que se sopla, en semitonos. */
	public static final int SOBRA = 2;
	private static final String[] NOMBRES = {"Do", "Do♯", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si"};

	/** @param baile el que toca sola la mano izquierda del acordeón, o null; @param notas de la octava, desde el do */
	public record Escala(String nombre, Baile baile, int... notas) {
		public static final Escala MAYOR = new Escala("Escala de do", 0, 2, 4, 5, 7, 9, 11);
		public static final Escala BLUES = new Escala("Escala de blues", 0, 3, 5, 6, 7, 10), ZINGARA = new Escala("Escala zíngara", 9, 11, 0, 3, 4, 5, 8);
		/** La del cante y el toque flamencos: de mi a mi, con el sol sostenido. */
		public static final Escala FLAMENCA = new Escala("Escala flamenca", 4, 5, 8, 9, 11, 0, 2);
		/** La de los solos de guitarra: empieza en el mi. */
		public static final Escala BLUES_MI = new Escala("Solo de blues", 4, 7, 9, 10, 11, 2);

		Escala(String nombre, int... notas) {
			this(nombre, null, notas);
		}

		/** Las que caben entre esas dos. */
		public int[] entre(int grave, int aguda) {
			return IntStream.rangeClosed(grave, aguda).filter(n -> Arrays.stream(this.notas).anyMatch(g -> g == Math.floorMod(n, 12))).toArray();
		}
	}

	private static final Map<String, Timbre> TODOS = Stream.of(
		new Timbre("trompeta", Manera.SOPLO, 55, 81, List.of(56, 59, 62, 65, 68, 71, 74, 77), List.of(Escala.MAYOR, Escala.BLUES), List.of(
			new Melodia("Himno de la alegría", 4, 10, 4, 10, 5, 10, 7, 10, 7, 10, 5, 10, 4, 10, 2, 10, 0, 10, 0, 10, 2, 10, 4, 10, 4, 15, 2, 5, 2, 20, 4, 10, 4, 10, 5, 10, 7, 10, 7, 10, 5, 10, 4, 10, 2, 10, 0, 10, 0, 10, 2, 10, 4, 10, 2, 15, 0, 5, 0, 20),
			new Melodia("When the Saints Go Marching In", 0, 7, 4, 7, 5, 7, 7, 28, SILENCIO, 7, 0, 7, 4, 7, 5, 7, 7, 28, SILENCIO, 7, 0, 7, 4, 7, 5, 7, 7, 14, 4, 14, 0, 14, 4, 14, 2, 28, SILENCIO, 7, 4, 7, 4, 7, 2, 7, 0, 21, 0, 7, 4, 14, 7, 14, 7, 7, 5, 28, SILENCIO, 7, 4, 7, 5, 7, 7, 14, 4, 14, 0, 14, 2, 14, 0, 32),
			new Melodia("Toque de diana", 7, 4, 12, 3, 12, 3, 12, 6, 7, 4, 12, 3, 12, 3, 12, 6, 7, 4, 12, 4, 16, 4, 19, 8, 16, 4, 12, 4, 16, 4, 12, 4, 7, 12)
		)),
		new Timbre("saxofon", Manera.SOPLO, 39, 67, List.of(41, 45, 49, 53, 57, 61, 65), List.of(Escala.MAYOR, Escala.BLUES), List.of(
			new Melodia("Amazing Grace", 0, 15, 5, 30, 9, 5, 7, 5, 5, 5, 9, 30, 7, 15, 5, 30, 2, 15, 0, 30, 0, 15, 5, 30, 9, 5, 7, 5, 5, 5, 9, 30, 7, 8, 9, 7, 12, 75, 9, 15, 12, 30, 9, 5, 7, 5, 5, 5, 9, 30, 7, 15, 5, 30, 2, 15, 0, 30, 0, 15, 5, 30, 9, 5, 7, 5, 5, 5, 9, 30, 7, 15, 5, 60),
			new Melodia("Swing Low, Sweet Chariot", 9, 14, 5, 42, 9, 14, 5, 7, 5, 7, 2, 14, 0, 14, 5, 7, 5, 7, 5, 7, 5, 7, 9, 14, 9, 7, 12, 7, 12, 56, 12, 14, 9, 42, 12, 14, 5, 7, 5, 7, 2, 14, 0, 14, 5, 7, 5, 7, 5, 7, 5, 7, 9, 14, 9, 7, 7, 7, 5, 56),
			new Melodia("Habanera de «Carmen»", 14, 8, 13, 8, 12, 5, 12, 5, 12, 6, 11, 8, 10, 8, 9, 8, 9, 4, 9, 4, 8, 8, 7, 8, 5, 3, 7, 2, 5, 3, 4, 4, 5, 4, 7, 8, 5, 8, 4, 8, SILENCIO, 8, 14, 8, 13, 8, 12, 5, 12, 5, 12, 6, 11, 8, 10, 8, 9, 8, 9, 4, 9, 4, 7, 8, 5, 8, 4, 3, 5, 2, 4, 3, 2, 4, 4, 4, 5, 8, 4, 8, 2, 24)
		)),
		new Timbre("violin", Manera.SOPLO, 55, 81, List.of(57, 61, 65, 69, 73, 77, 81), List.of(Escala.MAYOR, Escala.ZINGARA), List.of(
			new Melodia("La primavera", 12, 6, 16, 6, 16, 6, 16, 6, 14, 3, 12, 3, 19, 18, 19, 3, 17, 3, 16, 6, 16, 6, 16, 6, 14, 3, 12, 3, 19, 18, 19, 3, 17, 3, 16, 6, 17, 3, 19, 3, 17, 6, 16, 6, 14, 6, 11, 6, 7, 6, 12, 6, 16, 6, 16, 6, 16, 6, 14, 3, 12, 3, 19, 18, 19, 3, 17, 3, 16, 6, 16, 6, 16, 6, 14, 3, 12, 3, 19, 18, 19, 3, 17, 3, 16, 6, 17, 3, 19, 3, 17, 6, 16, 6, 14, 12, SILENCIO, 6, 12, 6, 19, 6, 17, 3, 16, 3, 17, 6, 19, 6, 21, 6, 19, 12, 12, 6, 19, 6, 17, 3, 16, 3, 17, 6, 19, 6, 21, 6, 19, 12, 12, 6, 21, 6, 19, 12, 17, 6, 16, 6, 14, 3, 12, 3, 14, 12, 12, 24),
			new Melodia("El invierno", 5, 12, 12, 6, 10, 6, 9, 12, 7, 6, 5, 6, 7, 12, 0, 12, SILENCIO, 12, 0, 12, 10, 6, 9, 6, 7, 6, 5, 6, 4, 12, 10, 12, 10, 12, 9, 12, SILENCIO, 12, 9, 12, 7, 12, 9, 6, 10, 6, 12, 12, 14, 6, 16, 6, 5, 12, 7, 6, 9, 6, 10, 12, 12, 6, 14, 6, 4, 12, 5, 6, 7, 6, 9, 12, 10, 6, 12, 6, 2, 12, 4, 6, 5, 6, 7, 12, 9, 6, 5, 6, 4, 24, SILENCIO, 12, 7, 6, 12, 6, 9, 12, 7, 6, 5, 6, 4, 18, 5, 6, 5, 48),
			new Melodia("Greensleeves", 9, 6, 12, 12, 14, 6, 16, 9, 18, 3, 16, 6, 14, 12, 11, 6, 7, 9, 9, 3, 11, 6, 12, 12, 9, 6, 9, 9, 8, 3, 9, 6, 11, 12, 8, 6, 4, 12, 9, 6, 12, 12, 14, 6, 16, 9, 18, 3, 16, 6, 14, 12, 11, 6, 7, 9, 9, 3, 11, 6, 12, 9, 11, 3, 9, 6, 8, 9, 6, 3, 8, 6, 9, 36, 19, 18, 19, 9, 18, 3, 16, 6, 14, 12, 11, 6, 7, 9, 9, 3, 11, 6, 12, 12, 9, 6, 9, 9, 8, 3, 9, 6, 11, 12, 8, 6, 4, 18, 19, 18, 19, 9, 18, 3, 16, 6, 14, 12, 11, 6, 7, 9, 9, 3, 11, 6, 12, 9, 11, 3, 9, 6, 8, 9, 6, 3, 8, 6, 9, 48)
		)),
		new Timbre("gaita", Manera.SOPLO, 71, 84, List.of(71, 72, 74, 76, 77, 79, 81, 83, 84), List.of(Escala.MAYOR), List.of(
			new Melodia("Asturias, patria querida", 12, 6, 16, 12, 16, 12, 17, 6, 16, 3, 17, 3, 19, 6, 21, 6, 19, 18, 19, 6, 21, 12, 17, 12, 21, 6, 19, 3, 17, 3, 19, 6, 19, 3, 17, 3, 16, 18, 12, 6, 16, 12, 16, 12, 17, 6, 16, 3, 17, 3, 19, 6, 21, 6, 19, 18, 19, 6, 21, 12, 17, 12, 21, 6, 19, 3, 17, 3, 19, 6, 19, 3, 17, 3, 16, 12, 12, 6, 12, 3, 12, 3, 21, 6, 21, 3, 19, 3, 21, 6, 21, 6, 23, 6, 23, 3, 21, 3, 19, 6, 16, 3, 17, 3, 19, 12, 21, 6, 21, 3, 19, 3, 17, 6, 14, 3, 16, 3, 17, 6, 17, 6, 19, 6, 19, 3, 19, 3, 21, 6, 19, 3, 17, 3, 16, 24),
			new Melodia("Muiñeira de Chantada", 24, 8, 23, 4, 19, 8, 21, 4, 23, 8, 19, 4, 21, 12, 19, 8, 17, 4, 14, 8, 16, 4, 17, 8, 19, 4, 16, 8, 12, 4, 24, 8, 23, 4, 19, 8, 21, 4, 23, 8, 19, 4, 21, 4, 23, 4, 21, 4, 19, 8, 17, 4, 14, 8, 16, 4, 17, 8, 19, 4, 12, 12, 24, 8, 23, 4, 19, 8, 21, 4, 23, 8, 19, 4, 21, 12, 19, 8, 17, 4, 14, 8, 16, 4, 17, 8, 19, 4, 16, 8, 12, 4, 24, 8, 23, 4, 19, 8, 21, 4, 23, 8, 19, 4, 21, 4, 23, 4, 21, 4, 19, 8, 17, 4, 14, 8, 16, 4, 17, 8, 19, 4, 12, 12, 12, 8, 19, 4, 23, 8, 21, 4, 21, 4, 17, 4, 14, 4, 21, 8, 19, 4, 19, 4, 16, 4, 12, 4, 19, 8, 17, 4, 14, 8, 11, 4, 21, 8, 19, 4, 19, 4, 16, 4, 19, 4, 23, 8, 21, 4, 21, 4, 17, 4, 14, 4, 21, 8, 19, 4, 19, 4, 16, 4, 12, 4, 19, 8, 17, 4, 14, 8, 16, 4, 12, 24),
			new Melodia("Amazing Grace", 12, 15, 17, 30, 21, 5, 19, 5, 17, 5, 21, 30, 19, 15, 17, 30, 14, 15, 12, 30, 12, 15, 17, 30, 21, 5, 19, 5, 17, 5, 21, 30, 19, 8, 21, 7, 24, 75, 21, 15, 24, 30, 21, 5, 19, 5, 17, 5, 21, 30, 19, 15, 17, 30, 14, 15, 12, 30, 12, 15, 17, 30, 21, 5, 19, 5, 17, 5, 21, 30, 19, 15, 17, 60),
			new Melodia("Scotland the Brave", 12, 12, 12, 9, 14, 3, 16, 6, 12, 6, 16, 6, 19, 6, 24, 12, 24, 9, 23, 3, 24, 6, 19, 6, 16, 6, 12, 6, 17, 12, 21, 9, 17, 3, 16, 6, 19, 6, 16, 6, 12, 6, 14, 12, 19, 9, 21, 3, 19, 6, 17, 6, 16, 6, 14, 6, 12, 12, 12, 9, 14, 3, 16, 6, 12, 6, 16, 6, 19, 6, 24, 12, 24, 9, 23, 3, 24, 6, 19, 6, 16, 6, 12, 6, 17, 12, 21, 9, 17, 3, 16, 6, 19, 6, 16, 6, 12, 6, 14, 12, 12, 9, 14, 3, 12, 24)
		)),
		new Timbre("guitarra", Manera.CUERDAS, 40, 81, List.of(41, 45, 49, 53, 57, 61, 65, 69, 73, 77), List.of(Escala.FLAMENCA, Escala.MAYOR), List.of()),
		new Timbre("electrica", Manera.CUERDAS, 40, 86, List.of(41, 45, 49, 53, 57, 61, 65, 69, 73, 77), List.of(Escala.BLUES_MI), List.of()),
		new Timbre("piano", Manera.TECLAS, 36, 96, List.of(38, 42, 46, 50, 54, 58, 62, 66, 70, 74, 78), List.of(Escala.MAYOR), Piezas.PIANO),
		new Timbre("keytar", Manera.TECLAS, 36, 84, List.of(38, 42, 46, 50, 54, 58, 62, 66, 70, 74, 78, 82), List.of(Escala.MAYOR), Piezas.TECLADO),
		new Timbre("bocina", Manera.SOPLO, 57, 76, List.of(58, 62, 66, 70, 74), List.of(Escala.MAYOR, Escala.BLUES), List.of(
			new Melodia("La cucaracha", 0, 3, 0, 3, 0, 3, 5, 9, 9, 6, 0, 3, 0, 3, 0, 3, 5, 9, 9, 12, 5, 6, 5, 3, 4, 3, 4, 3, 2, 3, 2, 3, 0, 12, 0, 3, 0, 3, 0, 3, 4, 9, 7, 6, 0, 3, 0, 3, 0, 3, 4, 9, 7, 12, 12, 6, 14, 3, 12, 3, 10, 3, 9, 3, 7, 3, 5, 12)
		)),
		new Timbre("acordeon", Manera.SOPLO, Acordeon.GRAVE, Acordeon.AGUDA, List.of(55, 59, 63, 67, 71, 75, 79, 83, 87), List.of(
			new Escala("Vals", Baile.VALS, 0, 2, 4, 5, 7, 9, 11), new Escala("Polca", Baile.POLCA, 0, 2, 4, 5, 7, 9, 11), new Escala("Tango", Baile.TANGO, 9, 11, 0, 2, 4, 5, 8), new Escala("Sin acompañamiento", 0, 2, 4, 5, 7, 9, 11)
		), List.of(
			new Melodia("Vals de la plaza", Baile.VALS, 6, 0, new int[] {21, 21, 43, 21, 21, 14, 40, 21, 0, 0, 43, 43, 21, 14, 40, 21}, 4, 6, 16, 3, 14, 3, 16, 6, 9, 6, 12, 3, 11, 3, 12, 6, 7, 6, 14, 3, 12, 3, 11, 6, 4, 6, 12, 3, 11, 3, 9, 6, 4, 6, 16, 3, 14, 3, 16, 6, 14, 6, 17, 3, 16, 3, 14, 6, 16, 6, 11, 3, 12, 3, 14, 6, 12, 6, 11, 6, 9, 6, 19, 6, 16, 3, 17, 3, 19, 6, 16, 6, 12, 3, 14, 3, 16, 6, 14, 6, 11, 3, 12, 3, 14, 6, 11, 6, 7, 3, 9, 3, 11, 6, 12, 6, 16, 3, 14, 3, 12, 6, 14, 6, 17, 3, 16, 3, 14, 6, 16, 6, 14, 3, 12, 3, 11, 6, 9, 18),
			new Melodia("Tarantela napolitana", Baile.TARANTELA, 3, 9, new int[] {21, 21, 21, 21, 14, 14, 21, 21, 40, 40, 21, 21, 40, 40, 21, 21, 0, 0, 43, 43, 43, 43, 0, 0, 0, 0, 43, 43, 43, 43, 0, 0, 21, 21, 21, 21, 21, 40, 21, 21, 21, 21, 0, 0, 21, 40, 21}, 21, 6, 21, 3, 16, 6, 16, 3, 21, 6, 21, 3, 16, 6, 16, 3, 16, 6, 16, 3, 17, 6, 17, 3, 17, 3, 19, 3, 17, 3, 17, 6, 16, 3, 16, 3, 17, 3, 16, 3, 16, 6, 14, 3, 14, 3, 16, 3, 14, 3, 14, 6, 12, 3, 12, 3, 14, 3, 12, 3, 12, 6, 11, 3, 12, 6, 11, 3, 9, 9, 16, 6, 17, 3, 19, 6, 19, 3, 21, 6, 19, 3, 17, 6, 16, 3, 14, 6, 16, 3, 17, 6, 17, 3, 19, 6, 17, 3, 16, 6, 14, 3, 12, 6, 16, 3, 19, 6, 19, 3, 21, 6, 19, 3, 17, 6, 16, 3, 14, 6, 16, 3, 17, 3, 19, 3, 17, 3, 16, 6, 14, 3, 12, 9, 9, 6, 11, 3, 12, 3, 11, 3, 12, 3, 14, 3, 12, 3, 11, 3, 12, 3, 11, 3, 12, 3, 14, 3, 12, 3, 11, 3, 12, 3, 11, 3, 9, 3, 8, 3, 9, 3, 11, 3, 9, 9, 9, 6, 11, 3, 12, 3, 11, 3, 12, 3, 14, 3, 12, 3, 14, 3, 16, 3, 14, 3, 16, 3, 17, 3, 16, 3, 14, 3, 12, 3, 11, 3, 9, 3, 8, 3, 9, 3, 11, 3, 9, 9),
			new Melodia("El choclo", Baile.TANGO, 5, 15, new int[] {14, 14, 14, 45, 45, 45, 45, 14, 14, 14, 38, 19, 19, 14, 45, 14}, 9, 5, 9, 5, 10, 5, 10, 5, 9, 5, 9, 5, 14, 5, 14, 5, 17, 5, 17, 5, 22, 5, 22, 3, 24, 4, 22, 3, 21, 10, SILENCIO, 5, 21, 5, 21, 5, 26, 5, 26, 5, 21, 5, 21, 5, 17, 5, 17, 5, 19, 5, 19, 5, 17, 5, 17, 3, 19, 4, 17, 3, 16, 10, SILENCIO, 5, 9, 5, 9, 5, 10, 5, 10, 5, 9, 5, 9, 5, 13, 5, 13, 5, 16, 5, 16, 5, 22, 5, 22, 3, 24, 4, 22, 3, 21, 10, SILENCIO, 5, 21, 5, 20, 5, 21, 5, 28, 5, 25, 5, 25, 5, 21, 5, 21, 5, 19, 5, 19, 5, 17, 5, 16, 3, 17, 4, 16, 3, 14, 10, SILENCIO, 5, 9, 5, 9, 5, 10, 5, 10, 5, 9, 5, 9, 5, 14, 5, 14, 5, 17, 5, 17, 5, 22, 5, 22, 3, 24, 4, 22, 3, 21, 10, SILENCIO, 5, 21, 5, 21, 5, 26, 5, 26, 5, 21, 5, 21, 5, 18, 5, 18, 5, 21, 5, 21, 5, 24, 5, 24, 3, 26, 4, 24, 3, 22, 10, SILENCIO, 5, 10, 5, 10, 5, 22, 5, 22, 5, 21, 5, 21, 5, 19, 5, 19, 5, 17, 5, 17, 5, 16, 5, 16, 3, 17, 4, 16, 3, 14, 5, 14, 5, 14, 5, 17, 5, 16, 5, 14, 5, 14, 3, 16, 4, 14, 3, 13, 5, 16, 5, 16, 5, 19, 5, 17, 5, 16, 5, 14, 30)
		)),
		golpes("tambor"), golpes("maracas"), golpes("pandereta"), golpes("triangulo"), golpes("castanuelas"), golpes("cencerro"), golpes("silbato")
	).collect(Collectors.toMap(Timbre::clave, t -> t));

	/**
	 * @param pasos parejas de semitono desde el do central, o SILENCIO, y los tics que dura
	 * @param otra lo que acompaña, de tres en tres: en qué tic empieza, el semitono y los tics que dura; o PEDAL y SIN_PEDAL en lugar del semitono
	 * @param baile el de la mano izquierda del acordeón, o null
	 */
	public record Melodia(String nombre, String autor, int[] pasos, int[] otra, Baile baile) {
		public static final int PEDAL = -98, SIN_PEDAL = -97;

		Melodia(String nombre, int... pasos) {
			this(nombre, "", pasos, new int[0]);
		}

		Melodia(String nombre, String autor, int[] pasos, int[] otra) {
			this(nombre, autor, pasos, otra, null);
		}

		/** Para el acordeón. @param tics los que dura un pulso del baile, y antes, los que pasan hasta el primer compás; @param acordes uno por compás */
		Melodia(String nombre, Baile baile, int tics, int antes, int[] acordes, int... pasos) {
			this(nombre, "", pasos, Bajos.escribe(baile, tics, antes, acordes), baile);
			for (int i = 1; i < this.otra.length; i += 3) {
				this.otra[i] -= DO;
			}
		}

		/** Quien toca con la mano izquierda del acordeón mientras suena. @param tic lo que dura cada uno, en milésimas */
		public Bajos bajos(float tic) {
			int[] teclas = this.otra.clone();
			for (int i = 1; i < teclas.length; i += 3) {
				teclas[i] += DO;
			}
			return new Bajos(this.baile, teclas, tic);
		}

		/** La de do, con las notas alteradas que lleva la melodía en lugar de sus vecinas. */
		public Escala escala() {
			boolean[] lleva = new boolean[12];
			for (int i = 0; i < this.pasos.length; i += 2) {
				if (this.pasos[i] != SILENCIO) {
					lleva[Math.floorMod(this.pasos[i], 12)] = true;
				}
			}
			boolean[] blanca = new boolean[12];
			Arrays.stream(Escala.MAYOR.notas).forEach(n -> blanca[n] = true);
			return new Escala("", IntStream.range(0, 12).filter(n -> lleva[n] || blanca[n] && !(lleva[(n + 1) % 12] && !blanca[(n + 1) % 12]) && !(lleva[(n + 11) % 12] && !blanca[(n + 11) % 12])).toArray());
		}
	}

	private static Timbre golpes(String clave) {
		return new Timbre(clave, Manera.GOLPES, Percusion.ABAJO, Percusion.ROCE, List.of(), List.of(), List.of());
	}

	/** @return null si no se toca nota a nota */
	public static Timbre de(String clave) {
		return TODOS.get(clave);
	}

	/** Si lleva un odre que no deja de sonar: siempre igual de fuerte, y sin cortarse entre nota y nota. */
	public boolean fuelle() {
		return this.clave.equals("gaita");
	}

	/** Si es el teclado electrónico ({@link Sintetizador}), que se toca de pie. Los demás de teclas son pianos. */
	public boolean electronico() {
		return this.clave.equals("keytar");
	}

	/** Si por dentro tiene teclas y, a la izquierda, botones que acompañan. */
	public boolean botones() {
		return this.clave.equals("acordeon");
	}

	/** Si lo que suena va siempre donde la mano, sin escalones, como la vara de un trombón: mientras no se suelta, de una nota a otra se desliza. Cada clic empieza una nota limpia. */
	public boolean vara() {
		return this.clave.equals("trompeta");
	}

	/** Si la nota tiembla al sacudir la mano: con los labios, con el arco o con el dedo en la cuerda. */
	public boolean vibra() {
		return this.cae() || this.clave.equals("violin") || this.manera == Manera.CUERDAS;
	}

	/** Si la nota se deja caer al soltar bajando la mano de golpe. */
	public boolean cae() {
		return this.dobla();
	}

	/** Si puede resbalar de una nota a otra, sin escalones: la trompeta, siempre; el saxofón, cuando se le pide. */
	public boolean desliza() {
		return this.vara() || this.dobla();
	}

	/** Si la boca puede doblar un poco la nota que suena: solo la caña de un saxofón. */
	public boolean dobla() {
		return this.clave.equals("saxofon");
	}

	/** Los segundos que se aguanta una nota, soplando como de costumbre, hasta quedarse sin aire; 0, si no se acaba: la gaita lleva un odre, y el acordeón, un fuelle. */
	public float aguanta() {
		return switch (this.clave) {
			case "trompeta" -> 11;
			case "saxofon" -> 9;
			case "silbato" -> 7;
			// La pera es pequeña.
			case "bocina" -> 3;
			default -> 0;
		};
	}

	/** El do desde el que se cuentan sus melodías: el saxofón es un barítono, y suena una octava más abajo que los demás. */
	public int desde() {
		return this.clave.equals("saxofon") ? DO - 12 : DO;
	}

	public static String nombre(int nota) {
		return NOMBRES[Math.floorMod(nota, 12)];
	}

	/** Entre cuáles elige quien toca sin el modpack, según la altura a la que mira: dos octavas como mucho. */
	int[] aLaVista() {
		int desde = Math.max(this.grave, this.desde() - 5);
		return this.escalas.getFirst().entre(desde, Math.min(this.aguda, desde + 24));
	}

	private int zona(int n) {
		return this.zonas.stream().min((a, b) -> Math.abs(a - n) - Math.abs(b - n)).orElseThrow();
	}

	/** @param letra a, b, l, m o c. En la gaita, las ligadas son iguales: le basta con una */
	public String sonido(int n, char letra) {
		if (this.manera == Manera.GOLPES) {
			return "instrumento." + this.clave + "_" + n + letra;
		}
		return "instrumento." + this.clave + "_" + this.zona(n) + (this.manera != Manera.SOPLO || this.botones() && letra != 'b' && letra != 'c' ? 'a' : letra == 'm' && this.fuelle() ? 'l' : letra);
	}

	/** Si es uno de los botones de la mano izquierda. */
	public boolean izquierda(int n) {
		return this.botones() && n >= 0 && n < Acordeon.BOTONES;
	}

	/** Cuánto se acelera la grabación para dar esa nota. */
	public float tono(int n) {
		return this.manera == Manera.GOLPES ? 1 : (float) Math.pow(2, (n - this.zona(n)) / 12.0);
	}

	/** Si puede sonar en él. En una canción, los que se soplan llegan un poco más arriba y un poco más abajo que al tocar libre. */
	private boolean llega(int n) {
		int sobra = this.manera == Manera.SOPLO ? SOBRA : 0;
		return n >= this.grave - sobra && n <= this.aguda + sobra;
	}

	/** Si lo que llega tiene sentido. */
	public boolean vale(Gesto g) {
		int cuerda = g.que() & 7;
		if ((this.manera == Manera.CUERDAS || this.manera == Manera.GOLPES) && g.que() >= Instrumento.CUERDA && g.que() < Instrumento.TAPA + 6 && cuerda < 6) {
			return g.que() >= Instrumento.TAPA || g.n() >= Cuerdas.nota(cuerda, 0) && g.n() <= Cuerdas.nota(cuerda, Guitarra.TRASTES) && g.fuerza() >= 0;
		}
		return switch (g.que()) {
			case Instrumento.CALLA, Instrumento.PEDAL -> true;
			case Instrumento.SONIDO -> this.electronico() && g.n() >= 0 && g.n() < Sintetizador.SONIDOS;
			case Instrumento.PALANCA -> this.electronico() || this.vibra();
			case Instrumento.TEMA -> g.n() == Tema.NINGUNO || g.n() < 0 && !Tema.de(this.clave).isEmpty() || Tema.de(g.n()) != null && Tema.de(g.n()).instrumentos().contains(this.clave);
			case Instrumento.DESLIZA -> this.desliza() && this.llega(g.n()) && g.fuerza() >= 0;
			case Instrumento.NOTA, Instrumento.SUELTA -> (this.llega(g.n()) || this.izquierda(g.n())) && g.fuerza() >= 0;
			default -> false;
		};
	}
}
