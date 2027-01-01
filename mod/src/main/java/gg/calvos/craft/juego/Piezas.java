package gg.calvos.craft.juego;

import gg.calvos.craft.juego.Timbre.Melodia;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Las piezas que se pueden seguir en los instrumentos de teclas. Las del piano son clásicas y sin derechos, arregladas para el servidor; la del teclado electrónico está hecha para él.
 * La mano derecha la toca el jugador, de Z a P en su teclado: nunca pasa de E5. La izquierda, el juego. Cada nota lleva su letra (C es do), su octava y lo que dura; «+» une las de un acorde, «-» es un silencio,
 * «|» es donde se cambia el pedal y «*», donde se levanta.
 */
final class Piezas {
	private static final String
		DO = " | C2 .5 G2 .5 C3 .5 E3 .5", SOL = " | G2 .5 D3 .5 G3 .5 B3 .5", LAM = " | A2 .5 E3 .5 A3 .5 C4 .5", MIM = " | E2 .5 B2 .5 E3 .5 G3 .5", FA = " | F2 .5 C3 .5 F3 .5 A3 .5",
		CUARTO = " | C2 1 E3+G3+B3 2", PRIMERO = " | G2 1 D3+F#3+B3 2",
		FRASE = " - 1 B4 1 D5 1 C5 1 B4 1 F#4 1 E4 1 F#4 1 G4 1 D4 3 B3 6";

	static final List<Melodia> PIANO = List.of(
		pieza("Himno de la alegría", "Ludwig van Beethoven", 10,
			"E4 1 E4 1 F4 1 G4 1 G4 1 F4 1 E4 1 D4 1 C4 1 C4 1 D4 1 E4 1 E4 1.5 D4 .5 D4 2 E4 1 E4 1 F4 1 G4 1 G4 1 F4 1 E4 1 D4 1 C4 1 C4 1 D4 1 E4 1 D4 1.5 C4 .5 C4 2",
			"| C3 1 E3+G3 1 G2 1 E3+G3 1 | G2 1 F3+B3 1 D3 1 F3+B3 1 | C3 1 E3+G3 1 G2 1 E3+G3 1 | G2 1 C3+E3 1 | G2 1 B2+F3 1 "
				+ "| C3 1 E3+G3 1 G2 1 E3+G3 1 | G2 1 F3+B3 1 D3 1 F3+B3 1 | C3 1 E3+G3 1 | A2 1 E3+G3 1 | G2 1 F3+B3 1 | C2 1 C3+E3+G3 1"),
		pieza("Canon", "Johann Pachelbel", 14,
			"E5 2 D5 2 C5 2 B4 2 A4 2 G4 2 A4 2 B4 2 C4 1 E4 1 G4 1 F4 1 E4 1 C4 1 E4 1 D4 1 C4 1 A3 1 C4 1 G4 1 F4 1 A4 1 G4 1 F4 1 E4 4",
			DO + SOL + LAM + MIM + FA + DO + FA + SOL + DO + SOL + " | A2 .5 E3 .5 A3 .5 E3 .5" + MIM + " | F2 .5 C3 .5 F3 .5 C3 .5" + DO + FA + SOL + " | C2 .5 G2 .5 C3 .5 E3 .5 G3+C4 2"),
		pieza("Gymnopédie n.º 1", "Erik Satie", 17,
			"- 6" + FRASE + FRASE,
			(CUARTO + PRIMERO).repeat(7)),
		pieza("Para Elisa", "Ludwig van Beethoven", 4,
			"E5 1 D#5 1 E5 1 D#5 1 E5 1 B4 1 D5 1 C5 1 A4 3 C4 1 E4 1 A4 1 B4 3 E4 1 G#4 1 B4 1 C5 3 E4 1 E5 1 D#5 1 E5 1 D#5 1 E5 1 B4 1 D5 1 C5 1 A4 3 C4 1 E4 1 A4 1 B4 3 E4 1 C5 1 B4 1 A4 6",
			"- 8 | A2 1 E3 1 A3 1 - 3 | E2 1 E3 1 G#3 1 - 3 | A2 1 E3 1 A3 1 * - 9 | A2 1 E3 1 A3 1 - 3 | E2 1 E3 1 G#3 1 - 3 | A2 1 E3 1 A3 4")
	);

	static final List<Melodia> TECLADO = List.of(
		pieza("Neón", "", 3,
			"C4 1 G4 1 C5 1 E5 1 C5 1 G4 1 F4 1 A4 1 C5 1 E5 1 C5 1 A4 1 G4 1 B4 1 D5 1 E5 1 D5 1 B4 1 C5 1 G4 1 E4 1 G4 1 C5 1 E5 1 "
				+ "E4 1 A4 1 C5 1 E5 1 C5 1 A4 1 F4 1 A4 1 C5 1 E5 1 C5 1 A4 1 G4 1 B4 1 D5 1 E5 1 D5 1 B4 1 E4 2 G4 2 C5 2 E5 5",
			"| C2 2 G2 2 C3+E3 2 | F2 2 C3 2 F3+A3 2 | G2 2 D3 2 G3+B3 2 | C2 2 G2 2 C3+E3 2 | A2 2 E3 2 A3 2 | F2 2 C3 2 F3+A3 2 | G2 2 D3 2 G3+B3 2 | C2 2 G2 2 C3+E3+G3 7")
	);

	private Piezas() {
	}

	/** @param tics lo que dura una unidad */
	private static Melodia pieza(String nombre, String autor, int tics, String derecha, String izquierda) {
		String[] d = derecha.trim().split("\\s+"), z = izquierda.trim().split("\\s+");
		int[] pasos = new int[d.length];
		for (int i = 0; i < d.length; i += 2) {
			pasos[i] = d[i].equals("-") ? Timbre.SILENCIO : semitono(d[i]);
			pasos[i + 1] = Math.round(Float.parseFloat(d[i + 1]) * tics);
		}
		IntStream.Builder otra = IntStream.builder();
		float t = 0;
		for (int i = 0; i < z.length; i++) {
			int ya = Math.round(t * tics);
			if (z[i].equals("|") || z[i].equals("*")) {
				otra.add(ya).add(z[i].equals("|") ? Melodia.PEDAL : Melodia.SIN_PEDAL).add(0);
				continue;
			}
			float dura = Float.parseFloat(z[i + 1]);
			for (String n : z[i++].split("\\+")) {
				if (!n.equals("-")) {
					otra.add(ya).add(semitono(n)).add(Math.round(dura * tics));
				}
			}
			t += dura;
		}
		return new Melodia(nombre, autor, pasos, otra.build().toArray());
	}

	/** Desde el do central. */
	private static int semitono(String n) {
		int octava = n.charAt(n.length() - 1) - '4';
		return "C D EF G A B".indexOf(n.charAt(0)) + (n.contains("#") ? 1 : 0) + 12 * octava;
	}
}
