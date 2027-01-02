package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Coro.Toque;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.musica.Percusion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lo que hace un instrumento al tocar su parte sin fallar ni una nota: con eso suena la de otra persona en cada juego, a compás aunque lo que toca tarde en llegar. */
public final class Toques {
	/** La fuerza de una nota y de un acorde de piano, y la de un rasgueo hacia abajo y hacia arriba; los flojos, menos. */
	private static final float NOTA = .68F, TECLA = .6F, ABAJO = .68F, ARRIBA = .56F, FLOJO = .62F;
	/** Lo que tarda la púa de una cuerda a la siguiente, cuántas coge hacia arriba y cada cuánto se repite un golpe en un redoble, en milésimas. */
	private static final float ENTRE = 9;
	private static final int HACIA_ARRIBA = 4, REDOBLA = 62;
	/** Con menos hueco que este entre dos notas, en milésimas, la primera se une a la segunda. */
	private static final int UNE = 25;

	private final List<Toque> l = new ArrayList<>();

	private Toques() {
	}

	public static List<Toque> de(Tema tema, Timbre t) {
		Toques suyos = new Toques();
		switch (t.manera()) {
			case SOPLO -> suyos.canta(tema, tema.baja(t.aguda()));
			case TECLAS -> suyos.teclea(tema);
			case CUERDAS -> {
				if (tema.acordes()) {
					suyos.rasguea(Acompanamiento.de(tema));
				} else {
					suyos.puntea(tema);
				}
			}
			case GOLPES -> suyos.golpea(tema);
		}
		suyos.l.sort(Comparator.comparingInt(Toque::muestra));
		return List.copyOf(suyos.l);
	}

	private void pon(float ms, byte que, int n, float fuerza, float tarda) {
		this.l.add(new Toque(Math.round(ms * Instrumento.HZ / 1000), que, n, fuerza, tarda));
	}

	/** Las que se deslizan, en dos: aquí se pasa de una a otra sin cortarla. */
	private void canta(Tema t, int baja) {
		int[] n = t.sonadas(false);
		for (int i = 0; i < n.length; i += 3) {
			int acaba = n[i] + n[i + 1];
			boolean ultima = i + 3 == n.length;
			this.pon(n[i], Instrumento.NOTA, n[i + 2] - baja, NOTA, 0);
			if (ultima || n[i + 3] - acaba > UNE || n[i + 5] == n[i + 2]) {
				this.pon(ultima ? acaba : Math.min(acaba, n[i + 3] - UNE), Instrumento.CALLA, 0, 0, 0);
			}
		}
	}

	private void teclea(Tema t) {
		for (int i = 0; i < t.cuantas(); i++) {
			this.pon(t.empieza(i), Instrumento.NOTA, t.nota(i), TECLA, 0);
			this.pon(t.acaba(i), Instrumento.SUELTA, t.nota(i), 0, 0);
		}
	}

	/** La misma cuerda puede sonar dos veces seguidas: antes se para. */
	private void puntea(Tema t) {
		for (int i = 0; i < t.cuantas(); i++) {
			this.pon(t.empieza(i), Instrumento.NOTA, t.nota(i), NOTA, 0);
			this.pon(i + 1 == t.cuantas() ? t.acaba(i) : Math.min(t.acaba(i), t.empieza(i + 1) - 1), Instrumento.CALLA, 0, 0, 0);
		}
	}

	private void rasguea(Acompanamiento a) {
		if (a == null) {
			return;
		}
		int[] antes = null;
		for (Acompanamiento.Golpe g : a.golpes()) {
			int[] t = g.acorde().trastes();
			for (int c = 0; antes != null && c < 6; c++) {
				if (antes[c] != t[c] && antes[c] != Cuerdas.MUDA) {
					this.pon(g.cuando() - 3, (byte) (Instrumento.TAPA + c), 0, 0, 0);
				}
			}
			antes = t;
			for (int k = 0, van = 0; k < 6 && (g.baja() || van < HACIA_ARRIBA); k++) {
				int c = g.baja() ? k : 5 - k;
				if (t[c] != Cuerdas.MUDA) {
					this.pon(g.cuando(), (byte) (Instrumento.CUERDA + c), Cuerdas.nota(c, t[c]), (g.baja() ? ABAJO : ARRIBA) * (g.fuerte() ? 1 : FLOJO) * (1 - .025F * van), ENTRE * van);
					van++;
				}
			}
		}
	}

	private void golpea(Tema t) {
		for (int i = 0; i < t.cuantas(); i++) {
			int que = t.nota(i) & Tema.FUERTE - 1;
			float f = t.nota(i) >= Tema.FUERTE ? .86F : .6F;
			if (que != Percusion.REDOBLE) {
				this.pon(t.empieza(i), Instrumento.NOTA, que, f, 0);
				continue;
			}
			for (int ms = t.empieza(i), k = 0; ms < t.acaba(i); ms += REDOBLA, k++) {
				this.pon(ms, Instrumento.NOTA, k % 2, f * (.45F + .4F * (ms - t.empieza(i)) / Math.max(1, t.acaba(i) - t.empieza(i))), 0);
			}
		}
	}
}
