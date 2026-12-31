package gg.calvos.craft.juego;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Los instrumentos que se tocan nota a nota, con notas grabadas: cada una tiene su ataque, se mantiene y se apaga. Lo usan el servidor y el juego de cada jugador.
 * De cada zona hay cuatro sonidos, «instrumento.CLAVE_ZONA» y una letra: a y b, con dos ataques distintos; l, ligada, que empieza sin ataque; y c, la sala al soltar.
 *
 * @param zonas los semitonos que están grabados; los demás salen del más cercano, a dos como mucho
 * @param frases los adornos que tiene, «instrumento.CLAVE_frase_N»
 * @param melodias las que enseña su teclado y toca al agacharse
 */
public record Timbre(String clave, List<Integer> zonas, List<String> frases, List<Melodia> melodias) {
	/** Las notas van del 0 al 24: dos octavas. */
	public static final int NOTAS = 25;
	/** Lo que puede pasar: soltar, una nota con su ataque, una ligada a la anterior, un adorno o cerrar el teclado. */
	public static final byte SOLTAR = 0, NOTA = 1, LIGADA = 2, FRASE = 3, CERRAR = 4;

	private static final Map<String, Timbre> TODOS = Map.of(
		"trompeta", new Timbre("trompeta", List.of(1, 5, 8, 10, 13, 17, 22, 25), List.of("Fanfarria", "Jazz", "Swing"), List.of(
			new Melodia("Himno de la alegría", 4, 6, 4, 6, 5, 6, 7, 6, 7, 6, 5, 6, 4, 6, 2, 6, 0, 6, 0, 6, 2, 6, 4, 6, 4, 9, 2, 3, 2, 12, 4, 6, 4, 6, 5, 6, 7, 6, 7, 6, 5, 6, 4, 6, 2, 6, 0, 6, 0, 6, 2, 6, 4, 6, 2, 9, 0, 3, 0, 12),
			new Melodia("Toque de diana", 7, 4, 12, 3, 12, 3, 12, 6, 7, 4, 12, 3, 12, 3, 12, 6, 7, 4, 12, 4, 16, 4, 19, 8, 16, 4, 12, 4, 16, 4, 12, 4, 7, 12)
		))
	);

	/** @param pasos parejas de semitono, o -1 si es un silencio, y los tics que dura */
	public record Melodia(String nombre, int... pasos) {
		public List<Integer> notas() {
			return IntStream.range(0, this.pasos.length / 2).map(i -> this.pasos[2 * i]).filter(n -> n >= 0).boxed().toList();
		}
	}

	/** @return null si no se toca nota a nota */
	public static Timbre de(String clave) {
		return TODOS.get(clave);
	}

	private int zona(int n) {
		int mejor = this.zonas.getFirst();
		for (int z : this.zonas) {
			mejor = Math.abs(z - n) < Math.abs(mejor - n) ? z : mejor;
		}
		return mejor;
	}

	/** @param letra a, b, l o c */
	public String sonido(int n, char letra) {
		return "instrumento." + this.clave + "_" + this.zona(n) + letra;
	}

	public String frase(int n) {
		return "instrumento." + this.clave + "_frase_" + n;
	}

	/** Cuánto se acelera la grabación para dar esa nota. */
	public float tono(int n) {
		return (float) Math.pow(2, (n - this.zona(n)) / 12.0);
	}

	/** Si lo que llega tiene sentido. */
	public boolean vale(byte que, byte n) {
		return switch (que) {
			case SOLTAR, CERRAR -> true;
			case NOTA, LIGADA -> n >= 0 && n < NOTAS;
			case FRASE -> n >= 0 && n < this.frases.size();
			default -> false;
		};
	}
}
