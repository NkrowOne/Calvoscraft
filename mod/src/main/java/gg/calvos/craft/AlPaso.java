package gg.calvos.craft;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Con cada paso de un jugador, Minecraft repasa todas las figuras y criaturas del mundo para decidir cuáles le enseña, estén
 * donde estén. En la ciudad son miles y, con treinta personas andando, ese repaso gastaba más que todo lo demás junto.
 *
 * <p>Lo que se ve o se deja de ver está a decenas de bloques: no cambia por dar un paso. El repaso se hace cuando el jugador
 * se ha movido bloque y medio, ha cambiado de trozo de terreno o de mundo, o ha pasado medio segundo; quieto lo hace, como
 * siempre, una vez por segundo. A los de Bedrock se les repasa en cada paso: sus textos flotantes se ocultan según desde
 * dónde miran.
 *
 * <p>Se desactiva con {@code AHORRO_PASOS=0}.
 */
public final class AlPaso {
	private static final boolean ACTIVO = !"0".equals(System.getenv("AHORRO_PASOS"));
	private static final double LEJOS = 1.5 * 1.5;
	private static final int TICS = 10;

	private AlPaso() {
	}

	/** @return si toca repasar ahora lo que este jugador tiene alrededor */
	public static boolean toca(ServerPlayer j, ServerLevel mundo) {
		if (!ACTIVO || !(j instanceof Recordado r)) {
			return true;
		}
		Recordado.Datos d = r.calvoscraft$recordado();
		int tic = mundo.getServer().getTickCount();
		double x = j.getX(), z = j.getZ(), dx = x - d.x, dz = z - d.z;
		// Mismo trozo: lo que se ve también depende de qué terreno tiene cargado.
		if (d.mundo == mundo && tic - d.tic < TICS && dx * dx + dz * dz < LEJOS && ((int) Math.floor(x) >> 4) == ((int) Math.floor(d.x) >> 4)
			&& ((int) Math.floor(z) >> 4) == ((int) Math.floor(d.z) >> 4) && !Bedrock.es(j)) {
			return false;
		}
		d.mundo = mundo;
		d.x = x;
		d.z = z;
		d.tic = tic;
		return true;
	}
}
