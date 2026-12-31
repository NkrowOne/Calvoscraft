package gg.calvos.craft;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Relative;

/**
 * Cuando un jugador entra en una zona sin preparar, el juego detiene el servidor entero hasta que la termina: varios
 * segundos para todos si hay que crearla. Aquí espera solo él, y el servidor sigue.
 */
public final class Terreno {
	/** Para devolver a un jugador a su sitio sin cambiar hacia dónde mira ni quitarle la velocidad. */
	public static final Set<Relative> SOLO_POSICION = EnumSet.of(Relative.X_ROT, Relative.Y_ROT, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z);

	/** Lo que mira el juego alrededor de un jugador para saber con qué choca. */
	private static final double CERCA = 1.5;

	private Terreno() {
	}

	/** @return si está listo ese punto, con lo que tiene al lado; no carga nada */
	public static boolean hay(ServerLevel nivel, double x, double z) {
		return hay(nivel, x, z, CERCA);
	}

	/** @param lados bloques que tienen que estar listos hacia cada lado */
	public static boolean hay(ServerLevel nivel, double x, double z, double lados) {
		int x1 = SectionPos.posToSectionCoord(x + lados);
		int z1 = SectionPos.posToSectionCoord(z + lados);
		for (int cx = SectionPos.posToSectionCoord(x - lados); cx <= x1; cx++) {
			for (int cz = SectionPos.posToSectionCoord(z - lados); cz <= z1; cz++) {
				if (nivel.getChunkSource().getChunkNow(cx, cz) == null) {
					return false;
				}
			}
		}
		return true;
	}
}
