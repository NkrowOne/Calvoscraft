package gg.calvos.craft.juego;

import gg.calvos.craft.musica.Coro.Toque;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.server.level.ServerPlayer;

/**
 * Una canción con su base, tocada con las teclas de la pantalla ({@link Teclas}). El tiempo lo lleva la canción: la tecla se ilumina un poco antes de que le toque y, mientras se acierta, la parte suena
 * a su hora. Así no se nota lo que tarda cada toque en llegar hasta aquí. Con un fallo, la parte se calla hasta el siguiente acierto.
 */
final class Pulso {
	enum Juicio { ACIERTO, FALLO, NADA }

	/**
	 * En milésimas: lo que se puede adelantar y retrasar un toque; lo que da tiempo a tocar desde que se ilumina su tecla, y lo que pasa como poco desde la nota anterior, para que se vea que
	 * es otra; lo que tarda de más en llegar todo a Bedrock, que lo recibe a tandas, y lo que cuenta como el mismo toque.
	 */
	private static final int PRONTO = 360, TARDE = 260, LUZ = 260, OTRA = 150, TANDA = 50, MISMO = 180;
	/** En milésimas: lo que hay como poco hasta la primera nota, lo que se espera a que se vaya la lista de canciones, lo que dura cada número de la cuenta atrás y el silencio que la pide. */
	private static final int CUENTA = 2600, LISTA = 600, NUMERO = 600, SILENCIO = 4500;
	/** En tics: cada cuánto se dice a los demás por dónde va, y lo que suena una nota equivocada. */
	private static final int AVISA = 20, EQUIVOCADA = 5;

	private final String clave;
	final Tema tema;
	/** Si se toca entre varios: entonces el tiempo lo lleva la banda y su parte la pone {@link Juntos}. */
	private final boolean juntos;
	/** Cuándo es cada toque, en milésimas, y con qué tecla. */
	private final int[] cuando, tecla;
	/** Lo que toca y, si son acordes, la melodía, que no se calla: la oye grabada quien lleva el modpack y se abre con sus notas. */
	private final Atril atril, melodia;
	/** Cuándo empieza la canción, en milésimas de este reloj. */
	private final long desde;
	/** El toque que viene, y el primero que le toca. */
	private int va;
	private final int primera;
	private int aciertos, tics, ultimo = -MISMO, calla = -1;
	/** Si va acertando, desde qué momento de la canción suena lo suyo y si los demás ya lo saben. */
	private boolean bien, abierta;
	private int abre;

	Pulso(ServerPlayer j, String clave, Tema tema, int[] cuando, int[] tecla) {
		this.clave = clave;
		this.tema = tema;
		this.cuando = cuando;
		this.tecla = tecla;
		this.juntos = Conjunta.de(tema) != null;
		Timbre t = Timbre.de(clave);
		this.atril = this.juntos ? null : new Atril(Toques.de(tema, t), t);
		this.melodia = this.juntos || !tema.acordes() ? null : new Atril(IntStream.range(0, tema.cuantas()).mapToObj(i -> new Toque(Math.round(tema.empieza(i) * Instrumento.HZ / 1000F), Instrumento.NOTA, tema.nota(i), .5F, 0)).toList(), t);
		this.desde = ahora() + Math.max(LISTA, CUENTA - cuando[0]);
		if (this.juntos) {
			if (Juntos.parte(j) != tema) {
				Juntos.empieza(j, tema, cuando[0]);
			}
			while (this.va + 1 < cuando.length && cuando[this.va] < Juntos.entra(j)) {
				this.va++;
			}
			Juntos.acierta(j, false, 100);
		}
		this.primera = this.va;
	}

	private static long ahora() {
		return System.nanoTime() / 1_000_000;
	}

	/** Por dónde va la canción, en milésimas; antes de empezar, menos de cero. */
	private int ms(ServerPlayer j) {
		return this.juntos ? Juntos.va(j) : (int) (ahora() - this.desde);
	}

	/** Si sigue con los demás, cuando se toca entre varios. */
	boolean sigue(ServerPlayer j) {
		return !this.juntos || Juntos.parte(j) == this.tema;
	}

	/** El toque que viene: los de antes ya se han tocado o se han pasado. */
	int va() {
		return this.va;
	}

	/** Si la tecla que toca ya está encendida. @param tarda lo que se tarda en saber que la ha tocado: se enciende antes para que la nota llegue a su hora */
	boolean luce(ServerPlayer j, int tarda) {
		if (!this.sigue(j) || this.va >= this.cuando.length) {
			return false;
		}
		int justa = this.cuando[this.va] - LUZ;
		return this.ms(j) >= Math.max(justa - tarda - TANDA, this.va == 0 ? Integer.MIN_VALUE : Math.min(justa, this.cuando[this.va - 1] + OTRA));
	}

	/** Los que lleva acertados, de cada cien. */
	int tanto() {
		return this.va == this.primera ? 100 : Math.round(100F * this.aciertos / (this.va - this.primera));
	}

	/** La cuenta atrás, antes de la primera nota y al final de un silencio largo: tres, dos, uno o, si no toca, cero. */
	int cuenta(ServerPlayer j) {
		if (!this.sigue(j) || this.va >= this.cuando.length || this.va > this.primera && this.cuando[this.va] - this.cuando[this.va - 1] < SILENCIO) {
			return 0;
		}
		int falta = this.cuando[this.va] - this.ms(j);
		return falta > 0 && falta <= 3 * NUMERO ? (falta + NUMERO - 1) / NUMERO : 0;
	}

	/** Un tic. @param tarda lo que se tarda en saber que ha tocado una tecla, en milésimas @return si queda canción */
	boolean tic(ServerPlayer j, int tarda) {
		if (!this.sigue(j)) {
			return false;
		}
		int ms = this.ms(j);
		while (this.va < this.cuando.length && ms > this.cuando[this.va] + TARDE + tarda + TANDA) {
			this.va++;
			this.bien = false;
		}
		List<Gesto> g = new ArrayList<>();
		if (!this.juntos && ms >= 0 && this.tics++ % AVISA == 0) {
			g.add(new Gesto(0, Instrumento.TEMA, (byte) this.tema.numero(), Tema.alto(ms), Tema.bajo(ms)));
		}
		if (this.calla >= 0 && --this.calla < 0 && !this.abierta) {
			g.add(new Gesto(0, Instrumento.CALLA, (byte) 0, (byte) 0, (byte) 0));
		}
		if (!g.isEmpty()) {
			Concierto.lee(j, this.clave, g, false);
		}
		this.suena(j, ms);
		return ms < this.tema.dura();
	}

	/** Lo suyo, hasta ese momento. Si ha acertado antes de hora, se espera a que le toque. */
	private void suena(ServerPlayer j, int ms) {
		boolean abre = this.bien && ms >= this.abre - TANDA / 2, cambia = abre != this.abierta;
		this.abierta = abre;
		if (this.juntos) {
			if (cambia) {
				Juntos.acierta(j, abre, this.tanto());
			}
			return;
		}
		List<Gesto> g = this.atril.lee(ms, abre);
		if (this.melodia != null) {
			g.addAll(this.melodia.lee(ms, true));
		}
		Concierto.lee(j, this.clave, g, false);
	}

	/** Ha tocado una tecla. */
	Juicio toque(ServerPlayer j, int cual) {
		if (!this.sigue(j) || this.va >= this.cuando.length) {
			return Juicio.NADA;
		}
		int ms = this.ms(j);
		if (cual == this.tecla[this.va] && ms >= this.cuando[this.va] - PRONTO) {
			if (!this.bien) {
				this.abre = this.cuando[this.va];
				this.bien = true;
			}
			this.va++;
			this.aciertos++;
			this.ultimo = ms;
			if (this.juntos && this.abierta) {
				Juntos.acierta(j, true, this.tanto());
			}
			this.suena(j, ms);
			return Juicio.ACIERTO;
		}
		if (ms - this.ultimo < MISMO || cual == this.tecla[this.va]) {
			// El mismo toque otra vez, o la que toca, pero demasiado pronto.
			return Juicio.NADA;
		}
		this.bien = false;
		this.suena(j, ms);
		this.calla = EQUIVOCADA;
		return Juicio.FALLO;
	}
}
