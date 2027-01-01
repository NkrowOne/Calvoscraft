package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Percusion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Los ritmos que se siguen con la percusión. El tiempo lo lleva quien toca: cada golpe suyo es el siguiente del ritmo.
 * En algunos lo acompaña una guitarra, que va con él: si se para, ella también. Son obras sin derechos de autor, populares o propias.
 */
public final class Compas {
	/** @param que uno de los de {@link Percusion}; en el silbato, siempre el mismo; @param fuerte si va acentuado; @param suena los tics que dura, si es un redoble o un pitido; @param dura los que pasan hasta el siguiente */
	public record Golpe(byte que, boolean fuerte, int suena, int dura) {
	}

	/** @param guitarra lo que lo acompaña, o null */
	public record Ritmo(String nombre, List<Golpe> golpes, Cuerdas.Pieza guitarra) {
		/** Lo que dura, en tics. */
		public int dura() {
			return this.golpes.stream().mapToInt(Golpe::dura).sum();
		}
	}

	private static final String TELL = "....3.2 ....3.2 3...3.4 ..043.2 ....3.2 ..0.3.4 ..043.2 ....3.2 3....34 ..00054 ..0..74 ..043.2 ....3.2 3...3.4 ..043.2 ....3.2 ..0..34 ..00072 .....72 ..0..54 ..42324 ..0.3.4 ..043.2 ....3.2 3...3.4 ..043.2 ....3.2 ..0.3.4 ..043.2 ....3.2 3....34 ..00054 ..0..74 ..00032 .....72 3....a4 ..000.4 .0....2 .....82 ..42172 .....52 3....34 ..00074 ..0..34 ";
	private static final String TELL_B = ".....72 .....72 0....74 ..20072 .....72 .2...74 ..20072 .....72 0....74 ..200c4 .2...74 ..200c4 0....74 ..200c4 ..4..74 ..44454 0....34 ..20024 .2...04 ..20072 .....72 0....74 ..20072 .....72 .2...74 ..20072 .....72 0....74 ..200c4 .2...74 ..200c4 ..0..74 ..423c4 .0...a4 ..42394 ..0..a4 ..42394 .0...a4 ";
	private static final String TELL_GOLPES = "b2 a2 B4 a2 b2 A4 b2 a2 B4 a4 B4 a2 b2 A4 b2 a2 B4 a2 b2 A4 b4 A4 b2 a2 B4 a2 b2 A4 b2 a2 B4 a4 B4 a2 b2 A10 b2 a2 b2 A4 b4 A4 b2 a2 B4 a2 b2 A4 b2 a2 B4 a4 B4 a2 b2 A4 b2 a2 B4 a2 b2 A4 b4 A4 b2 a2 B4 a2 b2 A4 b2 a2 B4 a4 B4 a2 b2 A10 b2 a2 b2 A4 b4 A4 b2 a2 B4 a2 b2 A4 b2 a2 B4 a4 B4 a4 B4 a4 B4 a4 B4 a4 B4 a2 b2 A4 b2 a2 B4 a2 b2 A4 b4 A4 b4 A4 b4 A4 b4 A4 b4 A4 b2 a2 B4 a2 b2 A4 b2 a2 B4 a4 B4 a2 b2 A4 b2 a2 B4 a2 b2 A4 b4 A4 b2 a2 B4 a2 b2 A4 b2 a2 B4 a4 B4 a2 b2 A10 b2 a2 b2 A4 b4 A4 B4 a4 B24";
	private static final String RADETZKY = ".....23 .....13 ..0..26 ..42323 .....13 .0...26 ..42323 .....13 ..0..26 ..42.06 .0..3.6 ..42323 .....13 ..0..26 ..42323 .....13 .0...26 ..42323 .....13 ..0..26 ..42376 .0...56 ..20253 .....23 .0...36 ..20276 0....56 ..42353 .....03 ..0..26 ..42376 .0...56 ..42353 .....23 .0...06 ..22296 .2..3.6 ..21376 .0...06 ..22253 .....43 0....53 .....73 ..20253 .....33 ..0..26 ..42323 .....13 .0...26 ..42323 .....13 ..0..26 ..42.06 .0..3.6 ..42323 .....13 ..0..26 ..42323 .....13 .0...26 ..42323 .....13 ..0..26 ..42376 .0...56 ..42353 .....23 0....46 ..213e6 0....c6 ..202.6 .0....6 ..202c6 .0...a6 ..423.6 .0...96 ..202.3 .....73 0....53 .....33 ..20223 .....03 ..0.3.6 ..423.6 ..023212";
	private static final String RADETZKY_GOLPES = "b3 a3 B6 a3 b3 A6 b3 a3 B6 a6 B6 a3 b3 A6 b3 a3 B6 a3 b3 A6 b6 A6 b3 a3 B6 a6 B6 a3 b3 A6 b6 A6 b3 a3 B6 a6 B6 a6 B6 a3 b3 A3 b3 a3 b3 A6 b3 a3 B6 a3 b3 A6 b6 A6 b3 a3 B6 a3 b3 A6 b3 a3 B6 a6 B6 a3 b3 A6 b6 A6 b6 A6 b6 A6 b6 A6 b3 a3 B3 a3 b3 a3 B6 a6 B12";
	private static final String BOLERO = "B9 a3 b3 a3 B9 a3 b3 a3 B9 a9 B9 a3 b3 a3 B9 a3 b3 a3 b3 a3 b3 A3 b3 a3 ";
	private static final String DANUBIO = "....3.7 .....27 .....57 ..0..57 ..423.7 ..423e7 .0...e7 ..423.7 ..423a7 ..0..a7 ..423.7 ..423.7 .0..3.7 ..42327 ..42357 .0...57 ..202.7 ..222f7 0....f7 ..222.7 ..20297 .0...97 ..202.7 ..202.7 0...2.7 ..20207 ..20277 .0...77 ..202.7 ..222f7 0....f7 ..222.7 ..20297 .0...97 ..202.7 ..202.7 0...2.7 ..20207 ..20277 ..0..77 ..423.7 ..423e7 .0...e7 ..423.7 ..423a7 ..0..a7 ..423.7 ..423.7 .0..3.7 ..42327 ..42357 ..0..a7 ..423.7 ..423e7 .0...e7 ..423.7 ..423a7 ..0..a7 ..423.7 ..423.7 .0..3.7 ..42327 ..42357 0....a7 ..200.7 ..200f7 .2...f7 ..200.7 ..200c7 0....c7 ..200.7 ..20007 .2...07 ..20037 ..20077 .0...77 ..202.7 ..202.7 0.....7 ..20247 ..20257 ..0..e7 ..423.7 ..423.7 .0....7 ..423a7 ..42327 0....27 ..200.7 ..20007 0....77 ..202.7 ..20257 ..0.3.7 ..42..7 ....3.7 ..023221";
	private static final String DANUBIO_GOLPES = "B35 a7 B14 a7 B56 a7 B14 a7 B56 a7 B14 a7 B56 a7 B14 a7 B56 a7 B14 a7 B56 a7 B14 a7 B42 A21 B21 A21 B21 A21 B21 A21 B21";
	private static final String NOCHE = ".3...38 ..2...4 .....54 ...0.38 .3...08 ..2...8 ...0..8 .3...38 ..2...4 .....54 ...0.38 .3...08 ..2...8 ...0..8 .2...a8 ..3...8 ...0.a8 ..0..78 ..3...8 ...0..8 .3...88 ..2...8 ...0.88 .3...38 ..2...8 ...0..8 .3...58 ..3...8 ...2.58 .3...88 ..3...4 .....74 ...2.58 .3...38 ..2...4 .....54 ...0.38 .3...08 ..2...8 ...0..8 .3...58 ..3...8 ...2.58 .3...88 ..3...4 .....74 ...2.58 .3...38 ..2...4 .....54 ...0.38 .3...08 ..2...8 ...0..8 .2...a8 ..3...8 ...0.a8 ..0..d8 ..3...4 .....a4 ...0.78 .3...88 ..2...8 ...0..8 .3...c8 ..2...8 ...0..8 3....88 ....138 ..2..08 3....38 ...4..4 .....14 ..3.3.8 .3..1.8 ..2...16 .3201024";
	private static final String CUCARACHA = "....3.3 ....3.3 ....3.3 3....36 ..000.3 .....73 ..0...3 ....3.3 ..043.3 ....3.3 3....36 ..000.3 .....73 ..0...6 ..000.6 3.....3 .....33 ..000.3 .....33 ..0..23 .....23 ..00003 .....03 ..0.3.6 ..42..6 .0....3 ....3.3 ..423.3 ....3.3 ..0..26 ..021.3 .....53 .0....3 ....3.3 ..423.3 ....3.3 ..0..26 ..021.3 .....53 .0....6 ..421.6 ..0...3 .....a3 ..421.3 .....c3 .0...a3 .....83 ..42173 .....53 3....76 ..000.3 .....33 ..0...3 ....3.3 ..04..3 ....3.3 3....33 .....33 ..00073 .....73 ..0..a6 ..000.3 .....73 3.....6 ..000.6 ..0...3 .....a3 ..000a3 .....c3 3....a3 .....83 ..00073 .....a3 .0...86 ..423.3 .....53 ..0...6 ..421.6 .0....3 ....3.3 ..42..3 ....3.3 ..0..23 .....23 ..42153 .....53 .0...86 ..423.3 .....53 ..0...6 ..421.6 .0....3 .....a3 ..421.3 .....c3 ..0..a3 .....83 ..42173 .....53 ..0..76 ..000.3 .....33 3.....6 ..000.6 32000312";
	private static final String BAMBA = ".....84 ..42384 .....84 .0...88 ..42384 ..42374 3.....4 .....34 ..000.8 .3....4 ..201.8 ..0...4 ..0...4 .....84 ..42384 .....84 .0...88 ..42384 ..42374 3.....4 .....34 ..000.4 .....34 .3...34 ..20138 ..0..54 ..0...4 .....24 ..423.4 .....54 .0...88 ..42374 ..42354 3....78 ..00038 .3....4 ..201.8 ..0...4 ..0...8 ..42384 .....84 .0...88 ..42384 ..42384 3....78 ..00034 .....34 .3...34 ..20138 ..0..54 ..0...4 .....24 ..423.4 .....54 .0...84 .....74 ..42354 ..42374 3....38 ..000.8 .3....4 ..201.8 ..0...4 32000316";
	private static final String CHACHA = ".0...012 ..22156 ..221.6 0....812 ..22176 ..22156 .0...712 ..22156 ..22136 0....012 ..221.6 ..221.6 ..0..512 ..323a6 ..323.6 .0...d12 ..323c6 ..323a6 ..0..c12 ..323a6 ..32386 .0...512 ..323.6 ..323.6 0....712 ..010c6 ..010.6 .2...a12 ..21386 ..21376 0....812 ..21376 ..21356 .2...412 ..243.6 ..243.6 .0...512 ..22186 ..221.6 0....712 ..22156 ..22146 .0...512 .0221012";
	private static final String CAMPANA = "3....310 ..00035 .....35 ..0..310 ..00025 .....35 ..0..510 ..421.5 .....25 .0..3.10 ..42..10 ..0..510 ..42155 .....75 .0...810 ..42175 .....55 3....710 ..000.5 .....55 ..0..310 ..000.10 3....310 ..00035 .....35 ..0..310 ..00025 .....35 ..0..510 ..421.5 .....25 .0..3.10 ..42..10 ..0..510 ..42155 .....75 .0...810 ..42175 .....55 3....310 ..000.10 ..0..710 ..000.5 .....85 3....75 .....55 ..000310 ..0..a10 ..000.5 .....c5 3....a5 .....85 ..000710 ..0..a10 ..000.5 .....a5 .0...910 ..202.5 .....55 .0...a10 ..421.5 .....85 ..0..75 .....55 ..000310 32000320";
	private static final String TARANTELA = "..22156 .....53 .0...06 .....03 ..22156 .....53 0....06 .....03 ..22106 .....03 ..0..16 .....13 ..32313 .....33 .....13 0....16 .....03 ..22103 .....13 .....03 ..0..06 ....3.3 ..323.3 .....03 ....3.3 0...3.6 ....1.3 ..221.3 ....3.3 ....1.3 0...1.6 ....0.3 ..011.6 ....0.3 0..2..9 ";
	private static final String TARANTELA_B = "..20106 .....13 .3...36 .....33 ..20156 .....33 .0...16 .....03 ..323.6 .....03 3....16 .....13 ..34336 .....13 3....06 ....3.3 ..201.6 .....03 .3...36 .....33 ..20156 .....33 .0...16 .....03 ..323.6 .....03 3....13 .....33 .....13 ..30006 ....3.3 3...1.9 ";
	private static final String SEVILLANAS = ".0...58 ..22174 .....84 ..22174 .....54 .0...c8 ..22188 ..22158 3....a8 ..00084 .....a4 ..00084 .....74 3....78 ..00058 ..00038 1....88 ..32174 .....84 ..32174 .....54 1....58 ..32138 ..32118 0....44 .....54 ..21374 .....54 ..24344 .....14 0....08 ..210.8 ..210.4 ..210.4 .0...58 ..22174 .....84 ..22174 .....54 .0...c8 ..22188 ..22158 3....a8 ..00084 .....a4 ..00084 .....74 3....78 ..00058 ..00038 1....88 ..32174 .....84 ..32174 .....54 1....58 ..32138 ..32118 0....44 .....54 ..21374 .....54 ..24344 .....14 02210024";
	private static final String SALSA = ".3..588 .....34 ....584 ..3...4 ....684 .....54 ....684 3.....4 ....8a4 .....74 ....8a4 ..3...4 ....684 .....54 ....584 .3..dc8 .....34 ....dc4 ..3...4 ....dd4 .....54 ....dd4 3.....4 ....ff4 .....74 ....ff4 ..3...4 ....dd4 .....54 ....dc4 ";
	private static final Map<String, List<Ritmo>> TODOS = Map.of(
		"tambor", List.of(
			ritmo("«Guillermo Tell», de Rossini", TELL_GOLPES, TELL + TELL + TELL_B + TELL + "3200034 3200034 32000324"),
			ritmo("«Marcha Radetzky», de Strauss", RADETZKY_GOLPES, RADETZKY),
			ritmo("«Bolero», de Ravel", BOLERO.repeat(3) + "B18", ".3....18 ...01018 ...01018 3.....18 ...01018 ...01018 ".repeat(3) + ".3201018"),
			ritmo("Redoble de circo", "r70+10 J16 r50+6 B8 a8 J24")
		),
		"maracas", List.of(
			ritmo("La cucaracha", "b3 a3 b3 " + "A6 b6 a6 b6 ".repeat(15) + "A6 b6 A12", CUCARACHA),
			ritmo("La bamba", "b4 A4 b4 a4 ".repeat(19) + "b4 A4 b4 A16", BAMBA),
			ritmo("Chachachá", "B12 a6 b6 A12 b6 a6 ".repeat(7) + "B12 A12", CHACHA)
		),
		"pandereta", List.of(
			ritmo("Campana sobre campana", "J10 a5 b5 J10 b5 a5 ".repeat(11) + "J10 a5 b5 J20", CAMPANA),
			ritmo("Tarantela napolitana", "J6 a3 b6 a3 ".repeat(32) + "J18", TARANTELA + TARANTELA + TARANTELA_B + TARANTELA + ".0221018")
		),
		"triangulo", List.of(
			ritmo("«El Danubio azul», de Strauss", DANUBIO_GOLPES, DANUBIO),
			ritmo("Noche de paz", "B24 a24 ".repeat(11) + "B24 A24", NOCHE)
		),
		"castanuelas", List.of(
			ritmo("Sevillanas", "r4 r4 b4 a4 B8 ".repeat(15) + "B24", SEVILLANAS)
		),
		"cencerro", List.of(
			ritmo("Salsa", "B8 a4 b4 A4 b4 a4 b4 A8 b4 a4 B4 a4 b4 a4 ".repeat(6) + "B16", SALSA.repeat(3) + ".3201016")
		),
		"silbato", List.of(
			ritmo("Árbitro de fútbol", "b6+6 b6+6 b30+10 b6+6 b6+6 b40"),
			ritmo("Batucada", "b3+3 b3+3 b9+3 b3+3 b3+3 b9+3 b3+3 b3+3 b3+3 b3+3 b18+6 ".repeat(3) + "b24"),
			ritmo("Tren de vapor", "b24+8 b24+8 b8+8 b40")
		)
	);

	private Compas() {
	}

	/** Si en alguno de los suyos la acompaña una guitarra. */
	public static boolean conGuitarra(String clave) {
		return TODOS.getOrDefault(clave, List.of()).stream().anyMatch(r -> r.guitarra != null);
	}

	/** @return null si no es de percusión */
	public static List<Ritmo> de(String clave) {
		return TODOS.get(clave);
	}

	/** Una letra por golpe, y los tics hasta el siguiente: b, hacia abajo; a, hacia arriba; j, los dos; r, un redoble. En mayúscula, va acentuado. Si hay dos números, el primero es lo que suena. */
	private static Ritmo ritmo(String nombre, String golpes) {
		return ritmo(nombre, golpes, null);
	}

	private static Ritmo ritmo(String nombre, String golpes, String guitarra) {
		List<Golpe> l = new ArrayList<>();
		for (String g : golpes.trim().split(" ")) {
			byte que = (byte) "bajr".indexOf(Character.toLowerCase(g.charAt(0)));
			String[] tics = g.substring(1).split("\\+");
			int suena = Integer.parseInt(tics[0]);
			l.add(new Golpe(que, Character.isUpperCase(g.charAt(0)), suena, suena + (tics.length > 1 ? Integer.parseInt(tics[1]) : 0)));
		}
		return new Ritmo(nombre, List.copyOf(l), guitarra == null ? null : Cuerdas.pieza("", guitarra));
	}
}
