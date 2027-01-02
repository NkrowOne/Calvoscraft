package gg.calvos.craft;

import net.minecraft.server.level.ServerLevel;

/**
 * Lo que se apunta en cada jugador para no repetir la misma cuenta miles de veces por segundo.
 * Lo lleva el propio jugador: al reaparecer o cambiar de mundo empieza de cero, y eso solo cuesta volver a calcularlo una vez.
 */
public interface Recordado {
	Datos calvoscraft$recordado();

	final class Datos {
		/** 0, sin mirar; 1, de Java; 2, de Bedrock con la cuenta unida. */
		byte bedrock;
		/** Dónde y cuándo se repasó por última vez qué figuras tiene cerca. */
		ServerLevel mundo;
		double x, z;
		int tic;
	}
}
