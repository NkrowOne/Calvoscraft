package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Plano;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * Cruzar un portal del Nether hacia terreno sin generar detenía el servidor varios segundos para todos.
 * Ahora se va preparando el otro lado desde que se pisa el portal, y se cruza cuando está listo.
 */
public final class Cruce {
	/** Lo que se prepara alrededor de la llegada, en chunks: lo que mira el juego para abrir el portal y los primeros pasos. */
	private static final int ALREDEDORES = 4;
	private static final int CADA_PEDIDO = 40;
	/** Lo más que se retrasa el viaje, en ticks. Después se cruza igualmente. */
	private static final int PACIENCIA = 20 * 20;

	private Cruce() {
	}

	/** Si esa zona y sus vecinas, hasta esa distancia, ya se pueden leer sin esperar. */
	public static boolean lista(Level nivel, int x, int z, int lejos) {
		if (nivel instanceof ServerLevel servidor) {
			for (int i = -lejos; i <= lejos; i++) {
				for (int k = -lejos; k <= lejos; k++) {
					if (servidor.getChunkSource().getChunkNow(x + i, z + k) == null) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/** Se llama en cada tick con alguien en un portal. Devuelve si ya cruza. */
	public static boolean cruzar(PortalProcessor paso, ServerLevel nivel, Entity quien, boolean puede, boolean toca) {
		if (!puede || !(quien instanceof ServerPlayer) || !paso.isSamePortal((Portal) Blocks.NETHER_PORTAL)) {
			return toca;
		}
		ServerLevel destino = nivel.getServer().getLevel(nivel.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
		if (destino == null) {
			return toca;
		}
		double escala = DimensionType.getTeleportationScale(nivel.dimensionType(), destino.dimensionType());
		BlockPos llegada = destino.getWorldBorder().clampToBounds(quien.getX() * escala, quien.getY(), quien.getZ() * escala);
		ChunkPos zona = ChunkPos.containing(destino.dimension() == Level.OVERWORLD ? Plano.fuera(llegada) : llegada);
		if (paso.getPortalTime() % CADA_PEDIDO == 1) {
			destino.getChunkSource().addTicketWithRadius(TicketType.PORTAL, zona, ALREDEDORES);
		}
		return toca && (lista(destino, zona.x(), zona.z(), ALREDEDORES) || paso.getPortalTime() > ((Portal) Blocks.NETHER_PORTAL).getPortalTransitionTime(nivel, quien) + PACIENCIA);
	}
}
