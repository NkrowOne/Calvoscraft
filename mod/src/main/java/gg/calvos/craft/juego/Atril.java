package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Coro.Toque;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Lee una partitura a su hora desde el servidor, tic a tic ({@link Toques}): así suena a compás la parte de quien toca una canción con las teclas de la pantalla o entre varios. */
final class Atril {
	/** En milésimas: medio tic, para no ir siempre tarde; lo que se adelanta la primera cuerda de un rasgueo a la última, y hasta cuándo se da todavía un golpe al abrirse. */
	private static final int MEDIO = 25, RASGUEO = 45, AUN = 300;

	private final List<Toque> l;
	private final Timbre.Manera manera;
	/** Si son acordes: entonces se tapan las cuerdas, sin tocar lo demás. */
	private final boolean rasguea;
	private int va;
	private boolean abierto;

	Atril(List<Toque> l, Timbre t) {
		this.l = l;
		this.manera = t.manera();
		this.rasguea = l.stream().anyMatch(Atril::cuerda);
	}

	private static boolean cuerda(Toque q) {
		return q.que() >= Instrumento.CUERDA && q.que() < Instrumento.TAPA;
	}

	private static int cuando(Toque q) {
		return Math.round(q.muestra() * 1000F / Instrumento.HZ);
	}

	/** Lo que hay que hacer en este tic. @param ms por dónde va la canción; @param suena si se oye: si no, se apaga lo que sonaba y se pasa de largo */
	List<Gesto> lee(int ms, boolean suena) {
		List<Gesto> g = new ArrayList<>();
		if (suena && !this.abierto) {
			this.entra(ms).forEach(q -> g.add(gesto(q, 0)));
		} else if (!suena && this.abierto) {
			IntStream.range(0, this.rasguea ? 6 : 1).forEach(c -> g.add(new Gesto(0, (byte) (this.rasguea ? Instrumento.TAPA + c : Instrumento.CALLA), (byte) 0, (byte) 0, (byte) 0)));
		}
		this.abierto = suena;
		for (; this.va < this.l.size() && cuando(this.l.get(this.va)) <= ms + MEDIO; this.va++) {
			if (suena) {
				g.add(gesto(this.l.get(this.va), ms));
			}
		}
		return g;
	}

	/** Las notas que ya tendrían que estar sonando o, si es un golpe, el que se acaba de pasar. */
	private List<Toque> entra(int ms) {
		Map<Integer, Toque> suenan = new LinkedHashMap<>();
		for (int i = Math.max(0, this.va - 64); i < this.va; i++) {
			Toque q = this.l.get(i);
			if (q.que() == Instrumento.CALLA) {
				suenan.clear();
			} else if (q.que() == Instrumento.SUELTA) {
				suenan.remove(q.n());
			} else if (q.que() == Instrumento.NOTA) {
				if (this.manera != Timbre.Manera.TECLAS) {
					suenan.clear();
				}
				suenan.put(q.n(), q);
			} else if (cuerda(q)) {
				suenan.put(Byte.MAX_VALUE + q.que(), q);
			}
		}
		boolean seApaga = this.manera == Timbre.Manera.GOLPES || this.manera == Timbre.Manera.CUERDAS;
		return suenan.values().stream().filter(q -> !seApaga || ms - cuando(q) <= AUN).toList();
	}

	private static Gesto gesto(Toque q, int ms) {
		int hace = cuerda(q) ? Math.round(RASGUEO - q.tarda()) : ms - cuando(q);
		return new Gesto(Math.clamp(hace, 0, 2 * RASGUEO), q.que(), (byte) q.n(), (byte) Math.round(q.fuerza() * 127), (byte) 0);
	}
}
