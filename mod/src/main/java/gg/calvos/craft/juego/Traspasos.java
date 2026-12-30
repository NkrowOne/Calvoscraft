package gg.calvos.craft.juego;

import java.util.UUID;

/** Todo lo que se paga entre jugadores pasa por aquí: envíos, mercado, recompensas y lo que venga después. Lo que uno entrega, descontado lo que recibe, crece con su tiempo de juego activo. */
final class Traspasos {
	static final int POR_HORA = 500;

	private Traspasos() {
	}

	/** Lo que todavía puede entregar a otros, aparte de los límites diarios de cada cosa. */
	static int margen(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return Math.max(0, Math.max(0, c.activo) * POR_HORA / 60 - c.entregadas);
	}

	/** Por qué no puede entregar esa cantidad, o null si puede. Cabe en la línea de los menús. */
	static String impide(UUID id, int n) {
		int margen = margen(id);
		return n <= margen ? null : margen == 0 ? "Límite entre jugadores alcanzado." : "Tu límite entre jugadores: " + Texto.numero(margen) + ".";
	}

	/** Lo que se añade donde hay sitio para explicarlo. */
	static String explicacion() {
		return " Cada hora de juego activo añade " + POR_HORA + " monedas.";
	}

	/** Lo que sale de una cuenta hacia otra. Si se devuelve, se apunta con {@link #entra}. */
	static void sale(UUID id, int n) {
		Parcelas.cambiar(id, c -> c.entregadas += n);
	}

	/** Lo que llega de otro jugador, ya sin comisión. */
	static void entra(UUID id, int n) {
		Parcelas.cambiar(id, c -> c.entregadas -= n);
	}
}
