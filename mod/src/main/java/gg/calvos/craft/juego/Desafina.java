package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

/**
 * Lo que suena cuando alguien muere tocando: unas notas desafinadas que se caen o, si es de percusión, el instrumento que rebota en el suelo. Y cuando se usa una guitarra para dar golpes.
 * Va por tics, como las melodías que suenan solas, y lo oyen quien tocaba y los que estaban cerca ({@link Concierto}).
 */
final class Desafina {
	/** Lo que dura, en tics, y cuándo se apagan una guitarra o un teclado. */
	static final int DURA = 48;
	private static final int ACABA = 31;
	/** Cuándo empieza la última nota de un instrumento de viento o de arco, cuándo se cae y cuántos semitonos. */
	private static final int ULTIMA = 10, CAE = 20, HONDO = 11;
	/** Cuándo se quedan sin aire el fuelle de un acordeón y la pera de una bocina. */
	private static final int SIN_AIRE = 28;
	/** En un acordeón: en qué tic se aprieta cada tecla que no es, y a cuántos semitonos está de la que sonaba. */
	private static final int[] TECLAS = {0, 1, 2, -2, 4, -3, 6, -6, 8, -8, 11, -13};
	/** Lo que rebota, en milésimas desde que se cae. */
	private static final int[] REBOTA = {0, 310, 540, 705, 825, 910, 970, 1015, 1050};
	/** Los dos rasgueos de una guitarra con todos los dedos en mal sitio, de la cuerda más grave a la más aguda. */
	private static final int[] MAL = {1, 0, 1, 2, 0, 2}, PEOR = {0, 1, 0, 1, 2, 0};
	/** Lo que suena al dar un golpe con ella: también con los dedos en mal sitio, y nunca dos veces seguidas lo mismo. En la eléctrica bastan tres cuerdas. */
	private static final int[][] GUITARRAZOS = {MAL, PEOR, {2, 1, 2, 1, 3, 2}, {0, 0, 1, 0, 0, 1}, {3, 4, 3, 5, 3, 4}}, CON_AMPLI = {{0, 1, 1}, {3, 4, 4}, {1, 2, 0}, {5, 6, 5}};
	/** Lo que se tarda de una cuerda a la siguiente al dar un golpe, en milésimas. */
	private static final int DE_GOLPE = 5;

	private Desafina() {
	}

	private static Gesto gesto(int que, int n, float fuerza, float dobla) {
		return new Gesto(0, (byte) que, (byte) n, (byte) Math.clamp(Math.round(fuerza), 0, 127), (byte) Math.clamp(Math.round(100 * dobla), -127, 127));
	}

	private static Gesto altura(float donde, float fuerza) {
		int n = Math.round(donde);
		return gesto(Instrumento.NOTA, n, fuerza, donde - n);
	}

	/** Lo que hay que tocar en ese tic. @param n la última nota que ha sonado, o -1 */
	static List<Gesto> gestos(Timbre t, int n, int tic) {
		return switch (t.manera()) {
			case GOLPES -> t.clave().equals("silbato") ? pitido(tic) : golpes(tic);
			case CUERDAS -> cuerdas(tic);
			case TECLAS -> teclas(n < 0 ? Timbre.DO + 4 : n, tic);
			case SOPLO -> {
				// Hace falta sitio para lo que baja.
				float desde = Math.clamp(n < 0 ? (t.grave() + t.aguda()) / 2F : n, t.grave() + (t.botones() ? 13 : 3), t.aguda() - 1);
				yield t.botones() ? acordeon(Math.round(desde) + 2, t.grave(), tic) : tic < ULTIMA ? dosMalas(desde, tic) : switch (t.clave()) {
					case "gaita" -> tic == ULTIMA ? List.of(gesto(Instrumento.NOTA, Math.round(desde) - 1, 127, .45F)) : tic == ULTIMA + 3 ? List.of(gesto(Instrumento.CALLA, HONDO, 0, 0)) : List.of();
					case "bocina" -> pera(desde, tic);
					default -> caida(desde, tic);
				};
			}
		};
	}

	/** Dos notas cortas que no eran. */
	private static List<Gesto> dosMalas(float desde, int tic) {
		return switch (tic) {
			case 0 -> List.of(altura(desde + .6F, 96));
			case 5 -> List.of(altura(desde - .55F, 104));
			case 4, 9 -> List.of(gesto(Instrumento.CALLA, 0, 0, 0));
			default -> List.of();
		};
	}

	/** La última: se sacude y se deja caer. */
	private static List<Gesto> caida(float desde, int tic) {
		if (tic >= CAE) {
			return tic == CAE ? List.of(gesto(Instrumento.CALLA, HONDO, 0, 0)) : List.of();
		}
		Gesto g = gesto(Instrumento.NOTA, Math.round(desde) - 2, 112, -.35F + .5F * Mth.sin(2 * Mth.PI * 4.7F * (tic - ULTIMA) / 20));
		return tic == ULTIMA ? List.of(gesto(Instrumento.PALANCA, 0, 120, 0), g) : List.of(g);
	}

	/** El último apretón de una pera de goma: se desinfla y baja hasta que no le queda nada. */
	private static List<Gesto> pera(float desde, int tic) {
		if (tic >= SIN_AIRE) {
			return tic == SIN_AIRE ? List.of(gesto(Instrumento.CALLA, 0, 0, 0)) : List.of();
		}
		float va = (tic - ULTIMA) / (float) (SIN_AIRE - ULTIMA);
		return List.of(gesto(Instrumento.NOTA, Math.round(desde) - 5, 118 * (1 - .7F * va), .3F - 1.5F * va * va + .12F * Mth.sin(2 * Mth.PI * 6 * (tic - ULTIMA) / 20)));
	}

	/** Las teclas que no eran, cada vez más abajo, y el fuelle que se queda sin aire. */
	private static List<Gesto> acordeon(int desde, int grave, int tic) {
		for (int i = 0; i < TECLAS.length; i += 2) {
			if (TECLAS[i] == tic) {
				return List.of(gesto(Instrumento.NOTA, Math.max(grave, desde + TECLAS[i + 1]), 108, 0));
			}
		}
		return tic < 11 || tic > SIN_AIRE ? List.of() : tic == SIN_AIRE ? List.of(gesto(Instrumento.CALLA, 0, 0, 0))
			: List.of(gesto(Instrumento.NOTA, Math.max(grave, desde + TECLAS[TECLAS.length - 1]), 104 * (1 - (tic - 11) / 20F), 0));
	}

	/** Dos rasgueos con los dedos donde no es y la cuerda más grave, que se queda sola. */
	private static List<Gesto> cuerdas(int tic) {
		List<Gesto> l = new ArrayList<>();
		if (tic == 0 || tic == 7) {
			int[] trastes = tic == 0 ? MAL : PEOR;
			for (int c = 0; c < trastes.length; c++) {
				Gesto g = gesto(Instrumento.CUERDA + c, Cuerdas.nota(c, trastes[c]), tic == 0 ? 112 : 88, c % 2 == 0 ? -.3F : .25F);
				l.add(new Gesto((trastes.length - 1 - c) * (tic == 0 ? 8 : 17), g.que(), g.n(), g.fuerza(), g.dobla()));
			}
		} else if (tic == 16) {
			l.add(gesto(Instrumento.CUERDA, Cuerdas.nota(0, 0), 104, -1.1F));
		} else if (tic == ACABA) {
			l.add(gesto(Instrumento.CALLA, 0, 0, 0));
		}
		return l;
	}

	/** Cuántos golpes distintos se pueden dar con esa guitarra. */
	static int guitarrazos(Timbre t) {
		return 2 * (t.clave().equals("electrica") ? CON_AMPLI : GUITARRAZOS).length;
	}

	/** Un golpe con una guitarra: todas las cuerdas casi a la vez, unas veces desde la más grave y otras desde la más aguda. @param cual menor que {@link #guitarrazos}; @param brio de 0 a 1 */
	static List<Gesto> guitarrazo(Timbre t, int cual, float brio) {
		boolean ampli = t.clave().equals("electrica");
		int[][] todos = ampli ? CON_AMPLI : GUITARRAZOS;
		int[] trastes = todos[cual % todos.length];
		List<Gesto> l = new ArrayList<>();
		if (ampli) {
			// Con tres cuerdas se oiría poco al lado de la española, que da con las seis.
			l.add(new Gesto(trastes.length * DE_GOLPE, (byte) Instrumento.PEDAL, (byte) 1, (byte) 0, (byte) 0));
		}
		for (int k = trastes.length - 1; k >= 0; k--) {
			int c = cual < todos.length ? trastes.length - 1 - k : k;
			Gesto g = gesto(Instrumento.CUERDA + c, Cuerdas.nota(c, trastes[c]), (ampli ? 78 : 60) + 46 * brio, c % 2 == 0 ? -.22F : .2F);
			l.add(new Gesto(k * DE_GOLPE, g.que(), g.n(), g.fuerza(), g.dobla()));
		}
		return l;
	}

	/** Se cae encima de las teclas, dos veces. */
	private static List<Gesto> teclas(int desde, int tic) {
		List<Gesto> l = new ArrayList<>();
		if (tic == 0) {
			l.add(gesto(Instrumento.PEDAL, 1, 0, 0));
		}
		if (tic == 1 || tic == 10) {
			int cuantas = tic == 1 ? 7 : 5, primera = Math.clamp(desde - (tic == 1 ? 4 : 17), 36, 84);
			for (int k = 0; k < cuantas; k++) {
				Gesto g = gesto(Instrumento.NOTA, primera + k, (tic == 1 ? 118 : 92) - 3 * k, 0);
				l.add(new Gesto((cuantas - 1 - k) * 7, g.que(), g.n(), g.fuerza(), g.dobla()));
			}
		} else if (tic == ACABA) {
			l.add(gesto(Instrumento.PEDAL, 0, 0, 0));
			l.add(gesto(Instrumento.CALLA, 0, 0, 0));
		}
		return l;
	}

	/** Cada bote, más bajo y más seguido. */
	private static List<Gesto> golpes(int tic) {
		List<Gesto> l = new ArrayList<>();
		for (int i = 0; i < REBOTA.length; i++) {
			if (REBOTA[i] / 50 == tic) {
				Gesto g = gesto(Instrumento.NOTA, i % 2 == 0 ? Percusion.ABAJO : Percusion.ARRIBA, 120 * (float) Math.pow(.84, i), 0);
				l.add(new Gesto(49 - REBOTA[i] % 50, g.que(), g.n(), g.fuerza(), g.dobla()));
			}
		}
		return l;
	}

	/** Un pitido que se corta y otro que se queda sin aire. */
	private static List<Gesto> pitido(int tic) {
		return switch (tic) {
			case 0 -> List.of(gesto(Instrumento.NOTA, Percusion.ABAJO, 118, 0));
			case 3, 18 -> List.of(gesto(Instrumento.CALLA, 0, 0, 0));
			case 5, 8, 11, 14 -> List.of(gesto(Instrumento.NOTA, Percusion.ABAJO, 112 - 7 * tic, 0));
			default -> List.of();
		};
	}
}
