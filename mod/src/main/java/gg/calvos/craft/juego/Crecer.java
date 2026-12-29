package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Plano;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Árboles, musgo, sculk y todo lo que crece se queda en la zona en la que empezó: ni en la calle ni en la parcela de al lado. */
public final class Crecer {
	private static final int LIBRE = Integer.MIN_VALUE;
	/** La zona de lo que está creciendo ahora mismo. Solo se toca desde el hilo del servidor. */
	private static int zona = LIBRE;

	private Crecer() {
	}

	public static void desde(Level nivel, BlockPos p) {
		zona = !nivel.isClientSide() && nivel.dimension() == Level.OVERWORLD ? Plano.zona(p.getX(), p.getZ()) : LIBRE;
	}

	public static void fin() {
		zona = LIBRE;
	}

	public static <T> T enSuZona(Level nivel, BlockPos p, Supplier<T> crecer) {
		int antes = zona;
		desde(nivel, p);
		try {
			return crecer.get();
		} finally {
			zona = antes;
		}
	}

	/** Si este bloque lo pone algo que ha crecido en otra zona. */
	public static boolean seSale(Level nivel, BlockPos p) {
		return zona != LIBRE && nivel.dimension() == Level.OVERWORLD && Plano.zona(p.getX(), p.getZ()) != zona;
	}
}
