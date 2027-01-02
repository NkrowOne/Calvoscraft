package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * El tapete de la ruleta: cada casilla en la que se puede apostar, los números que cubre, lo que paga y dónde se pone su ficha. Lo usan la mesa ({@link MesaRuleta}), sus menús y la ventana del modpack.
 * Lo que devuelve cada apuesta lo comprueba herramientas/pruebas/mesas.py.
 */
public final class Tapete {
	/** Los números del plato, en el sentido de las agujas del reloj. */
	public static final List<Integer> ORDEN = List.of(0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26);
	public static final Set<Integer> ROJOS = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);
	/** Las casillas: del 0 al 36, los números; después, las docenas, las sencillas, las filas de doce y, desde {@link #ENTRE}, las que se ponen en las líneas, entre varios números. */
	public static final int DOCENA = 37, PAR = 40, ROJO = 41, NEGRO = 42, IMPAR = 43, BAJOS = 44, ALTOS = 45, FILA = 46, ENTRE = 49, CASILLAS = 157;
	/** Lo más que se puede poner en una casilla y en una tirada. */
	public static final int POR_CASILLA = 100, POR_TIRADA = 500;
	/** Cada apuesta recibe esto repartido entre los números que cubre: 36 veces lo puesto por uno, el doble por dieciocho. */
	private static final int REPARTE = 36;

	/** @param x y @param y dónde va su ficha, en medias casillas: el 3 es (1, 1); el cero, (-1, 3); las docenas y las sencillas, debajo de los números */
	private record Casilla(String nombre, List<Integer> numeros, int x, int y) {
	}

	private static final List<Casilla> TODAS = new ArrayList<>();
	private static final Map<Integer, Integer> SITIOS = new HashMap<>();

	static {
		poner("Número 0", List.of(0), -1, 3);
		for (int n = 1; n <= 36; n++) {
			poner("Número " + n, List.of(n), 2 * columna(n) + 1, 2 * fila(n) + 1);
		}
		for (int i = 0; i < 3; i++) {
			poner("Del " + (12 * i + 1) + " al " + 12 * (i + 1), IntStream.rangeClosed(12 * i + 1, 12 * (i + 1)).boxed().toList(), 8 * i + 4, 7);
		}
		grupo("Par", 2, n -> n % 2 == 0);
		grupo("Rojo", 3, ROJOS::contains);
		grupo("Negro", 4, n -> !ROJOS.contains(n));
		grupo("Impar", 5, n -> n % 2 == 1);
		grupo("Del 1 al 18", 1, n -> n <= 18);
		grupo("Del 19 al 36", 6, n -> n > 18);
		for (int i = 1; i <= 3; i++) {
			int primero = i;
			poner("Fila del " + i + " al " + (33 + i), IntStream.range(0, 12).mapToObj(k -> 3 * k + primero).toList(), 25, 2 * fila(i) + 1);
		}
		for (int c = 0; c < 12; c++) {
			int a = 3 * c + 1;
			// En la línea de la izquierda de cada columna. A la izquierda de la primera está el cero.
			for (int n = a; n < a + 3; n++) {
				entre(2 * c, 2 * fila(n) + 1, c == 0 ? List.of(0, n) : List.of(n - 3, n));
			}
			for (int n = a; n < a + 2; n++) {
				entre(2 * c, 2 * fila(n), c == 0 ? List.of(0, n, n + 1) : List.of(n - 3, n - 2, n, n + 1));
				entre(2 * c + 1, 2 * fila(n), List.of(n, n + 1));
			}
			entre(2 * c, 6, c == 0 ? List.of(0, 1, 2, 3) : IntStream.range(a - 3, a + 3).boxed().toList());
			entre(2 * c + 1, 6, List.of(a, a + 1, a + 2));
		}
		if (TODAS.size() != CASILLAS) {
			throw new IllegalStateException("El tapete tiene " + TODAS.size() + " casillas");
		}
	}

	private Tapete() {
	}

	private static int columna(int n) {
		return (n - 1) / 3;
	}

	/** El 1 queda abajo y el 3, arriba. */
	private static int fila(int n) {
		return 2 - (n - 1) % 3;
	}

	private static void poner(String nombre, List<Integer> numeros, int x, int y) {
		SITIOS.put(clave(x, y), TODAS.size());
		TODAS.add(new Casilla(nombre, numeros, x, y));
	}

	private static void grupo(String nombre, int puesto, IntPredicate es) {
		poner(nombre, IntStream.rangeClosed(1, 36).filter(es).boxed().toList(), 4 * puesto - 2, 9);
	}

	private static void entre(int x, int y, List<Integer> numeros) {
		String todos = numeros.stream().limit(numeros.size() - 1).map(String::valueOf).collect(Collectors.joining(", ")) + " y " + numeros.getLast();
		poner(switch (numeros.size()) {
			case 2 -> "Pareja " + todos;
			case 3 -> "Trío " + todos;
			case 4 -> "Esquina " + todos;
			default -> "Seis números, del " + numeros.getFirst() + " al " + numeros.getLast();
		}, numeros, x, y);
	}

	private static int clave(int x, int y) {
		return 64 * y + x + 1;
	}

	/** La casilla cuya ficha va en ese punto, en medias casillas, o -1 si no hay ninguna. */
	public static int en(int x, int y) {
		return SITIOS.getOrDefault(clave(x, y), -1);
	}

	public static int x(int casilla) {
		return TODAS.get(casilla).x;
	}

	public static int y(int casilla) {
		return TODAS.get(casilla).y;
	}

	public static String nombre(int casilla) {
		return TODAS.get(casilla).nombre;
	}

	public static List<Integer> numeros(int casilla) {
		return TODAS.get(casilla).numeros;
	}

	/** Lo que se recibe por cada moneda puesta ahí, contando la apuesta. */
	public static int paga(int casilla) {
		return REPARTE / numeros(casilla).size();
	}

	/** Lo que recibe por todo lo que ha puesto si sale ese número. */
	public static int paga(int[] pone, int n) {
		int recibe = 0;
		for (int c = 0; c < CASILLAS; c++) {
			recibe += pone[c] > 0 && numeros(c).contains(n) ? pone[c] * paga(c) : 0;
		}
		return recibe;
	}

	public static int suma(int[] pone) {
		return IntStream.of(pone).sum();
	}

	/**
	 * La apuesta que va del primer número al último, sin importar cuál se diga antes: una pareja, un trío, una esquina, seis números, una docena, una fila entera, del 1 al 18 o del 19 al 36.
	 * @return la casilla, o -1 si no hay ninguna apuesta así
	 */
	public static int entre(int uno, int otro) {
		if (uno == 0 || otro == 0) {
			int n = uno + otro;
			return n < 1 || n > 3 ? -1 : en(0, 2 * fila(n) + 1);
		}
		int columnas = Math.abs(columna(uno) - columna(otro)), filas = Math.abs(fila(uno) - fila(otro));
		if (columnas > 1) {
			for (int c = DOCENA; c < ENTRE; c++) {
				List<Integer> n = numeros(c);
				if ((c < PAR || c >= BAJOS) && n.getFirst() == Math.min(uno, otro) && n.getLast() == Math.max(uno, otro)) {
					return c;
				}
			}
			return -1;
		}
		if (columnas + filas == 0) {
			return -1;
		}
		// La línea o el centro entre los dos; los tríos y los seis van en la de abajo del todo.
		return en(columna(uno) + columna(otro) + 1, filas == 2 ? 6 : fila(uno) + fila(otro) + 1);
	}
}
