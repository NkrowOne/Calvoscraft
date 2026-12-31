package gg.calvos.craft.juego;

import java.security.SecureRandom;

/** El azar de lo que se gana: sorteos, cápsulas y sorpresas. El de cada jugador es solo para lo que se ve y se oye. */
final class Azar {
	static final SecureRandom SORTEO = new SecureRandom();

	private Azar() {
	}
}
