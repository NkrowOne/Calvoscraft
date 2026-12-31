package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Guitarra;
import java.util.Arrays;
import java.util.List;

/**
 * Lo que se toca en una guitarra: acordes, que se eligen y se rasguean, y piezas, que se siguen cuerda a cuerda.
 * Los trastes van siempre de la cuerda más grave a la más aguda.
 */
public record Cuerdas(List<Serie> series, List<Pieza> piezas) {
	/** En lugar del traste de una cuerda que no suena. */
	public static final int MUDA = -1;

	/** Un acorde con su nombre. */
	public record Acorde(String nombre, int... trastes) {
	}

	/** Los acordes entre los que se elige a la vez, seis como mucho: todos suenan bien después de cualquier otro. */
	public record Serie(String nombre, List<Acorde> acordes) {
	}

	/** Lo que se pulsa a la vez, y los tics que pasan hasta el siguiente. */
	public record Paso(int dura, int... trastes) {
	}

	public record Pieza(String nombre, List<Paso> pasos) {
		/** Lo que dura, en tics. */
		int dura() {
			return this.pasos.stream().mapToInt(Paso::dura).sum();
		}
	}

	private static final Cuerdas ESPANOLA = new Cuerdas(List.of(
		serie("Acordes de do mayor", "Do .32010 Rem ..0231 Mim 022000 Fa 133211 Sol 320003 Lam .02210"),
		serie("Cadencia andaluza", "Lam .02210 Sol 320003 Fa 133211 Mi 022100 Rem ..0231 Do .32010")
	), List.of(
		pieza("Himno de la alegría", 
			".3201010 .3201010 32000110 .3201310 .3201310 32000110 .3201010 32003.10 .3201.10 .3201.10 32003.10 .3201010 .3201015 32003.5 32003.20 .3201010 .3201010 32000110 .3201310 .3201310 32000110 .3201010 32003.10 .3201.10 .3201.10 32003.10 .3201010 32003.15 .3201.5 .3201.30"),
		pieza("«Lágrima», de Tárrega", 
			"..2..411 ....0.11 ..4..511 ....0.11 ..6..711 ....0.11 .6..7.11 ...4..11 ..7...11 ...4..11 7.....11 ...4..11 .7...411 ....0.11 ..4..511 ....0.11 ..6..711 ....0.11 .6..7.11 ...4..11 ..7...11 ...4..11 7.....11 ...4..11 ..b..c11 ...9..11 ....0b11 ...9..11 ..7..911 ....7.11 ..9..711 ....9.11 ....2.11 .....011 .....211 .....511 ...4.411 ....5.11 ...32.11 .....211 .2....11 ...24.11 ..21.022 0.....22"),
		pieza("«Adelita», de Tárrega", 
			"0....c8 .....b8 .....817 ...98.17 .0...a8 .....88 ....7.17 ..a..017 7....88 .....78 ...8..17 ..788.15 ....7.2 0.....8 .....08 ....0.8 .....08 ....8.8 .....78 0....c8 .....b8 .....817 ...98.17 .0...a8 .....88 ....7.17 ..a..017 7....88 .....78 ...8..17 ..788.17 ...00017 0.....17")
	));

	private static final String MI = "02....8 02....4 04....8 04....4 05....8 05....4 04....8 04....4 ", LA = MI.replaceAll("(..)(....)(\\d)", ".$1...$3"), SI = ".24...8 .24...4 .26...8 .26...4 .27...8 .27...4 .26...8 .26...4 ";
	private static final Cuerdas ELECTRICA = new Cuerdas(List.of(
		serie("Acordes de rock", "Mi 022400 Sol 3.0033 La .02255 Si .24477 Do .3.013 Re ..0235")
	), List.of(
		pieza("Blues en mi", MI + MI + MI + MI + LA + LA + MI + MI + SI + LA + MI + "02....8 02....4 04....8 04....4 .24...12 .24...12 02213040"),
		pieza("«En la gruta del rey de la montaña», de Grieg", 
			"0.....8 2.....8 3.....8 .0....8 .2....8 3.....8 .2....16 .1....8 2.....8 .1....16 .0....8 1.....8 .0....16 0.....8 2.....8 3.....8 .0....8 .2....8 3.....8 .2....8 ..2...8 ..0...8 .2....8 3.....8 .2....8 ..0...32 ..2...8 ..4...8 ...0..8 ...2..8 ....0.8 ...0..8 ....0.16 ...3..8 ..4...8 ...3..16 ...2..8 ..3...8 ...2..16 ..2...8 ..4...8 ...0..8 ...2..8 ....0.8 ...0..8 ....0.8 .....08 ....3.8 ....0.8 ...0..8 ....0.4 02....8 24....8 35....8 .02...8 .24...8 35....8 .24...16 .13...8 24....8 .13...16 .02...8 13....8 .02...16 02....8 24....8 35....8 .02...8 .24...8 35....8 .24...8 ..24..8 ..02..8 .24...8 35....8 .24...16 02240040"),
		pieza("«El verano», de Vivaldi", 
			".....74 .....54 .....34 .....24 .....04 ....4.4 ....2.4 ....0.4 ...2..4 ...0..4 ..4...4 ..2...4 ..2...4 ..2...4 ..2...4 ..2...4 ..2...14 .....c4 .....a4 .....84 .....74 ....a.4 ....8.4 ....7.4 .....04 ...7..4 ..a...4 ....0.4 ..7...4 ..7...4 ..7...4 ..7...4 ..7...4 ..7...14 .....f4 .....e4 .....c4 .....a4 .....84 .....74 .....54 ....8.4 ....7.4 .....04 ...7..4 ...5..4 ...5..4 ...5..4 ...5..4 ...5..4 ...5..14 02240040"),
		pieza("Tocata y fuga en re menor, de Bach", 
			".....73 .....52 .....730 .....53 .....33 .....23 .....03 ....4.10 .....030 ...4..3 ...2..2 ...4..24 ..4...6 ..5...6 ..1...10 ..2...30 .2....3 .0....2 .2....24 .0....3 3.....3 2.....6 0.....24 ..1...8 ..4...8 ...2..8 ....1.24 02210040")
	));

	/** @return null si no es una guitarra */
	public static Cuerdas de(String clave) {
		return switch (clave) {
			case "guitarra" -> ESPANOLA;
			case "electrica" -> ELECTRICA;
			default -> null;
		};
	}

	/** Los trastes de los que se pulsan: un punto si no suena, y de la a en adelante, desde el diez. */
	private static int[] trastes(String s) {
		return s.chars().map(c -> c == '.' ? MUDA : Character.digit(c, 36)).toArray();
	}

	private static Serie serie(String nombre, String acordes) {
		String[] p = acordes.split(" ");
		Acorde[] l = new Acorde[p.length / 2];
		Arrays.setAll(l, i -> new Acorde(p[2 * i], trastes(p[2 * i + 1])));
		return new Serie(nombre, List.of(l));
	}

	private static Pieza pieza(String nombre, String pasos) {
		return new Pieza(nombre, Arrays.stream(pasos.trim().split(" ")).map(p -> new Paso(Integer.parseInt(p.substring(6)), trastes(p.substring(0, 6)))).toList());
	}

	/** La nota de una cuerda en un traste. */
	public static int nota(int cuerda, int traste) {
		return Guitarra.AIRE[cuerda] + traste;
	}
}
