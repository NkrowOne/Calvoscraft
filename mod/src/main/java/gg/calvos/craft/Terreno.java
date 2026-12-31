package gg.calvos.craft;

import gg.calvos.craft.mixin.ChunkMapAccessor;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Cuando un jugador entra en una zona sin preparar, el juego detiene el servidor entero hasta que la termina: varios
 * segundos para todos si hay que crearla. Aquí espera solo él, y el servidor sigue.
 */
public final class Terreno {
	/** Para devolver a un jugador a su sitio sin cambiar hacia dónde mira ni quitarle la velocidad. */
	public static final Set<Relative> SOLO_POSICION = EnumSet.of(Relative.X_ROT, Relative.Y_ROT, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z);

	/** Lo que mira el juego alrededor de un jugador para saber con qué choca. */
	private static final double CERCA = 1.5;

	/**
	 * Mientras piensan las criaturas o trabajan los bloques, lo que cae en un trozo que nunca se ha terminado de crear cuenta como
	 * vacío, en vez de detener el servidor hasta crearlo: ahí todavía no hay nada que encontrar. Solo lo usa el hilo del juego.
	 */
	public static boolean sinCrear;

	/** El último trozo vacío que se dio: suelen pedir el mismo muchas veces seguidas. */
	private static EmptyLevelChunk vacio;

	private Terreno() {
	}

	/** @return si ese trozo nunca ha estado terminado; si está guardado entero, no, aunque haya que cargarlo */
	public static boolean nuevo(ServerLevel nivel, int x, int z) {
		ChunkMapAccessor zonas = (ChunkMapAccessor) nivel.getChunkSource().chunkMap;
		ChunkHolder zona = zonas.calvoscraft$visibles().get(ChunkPos.pack(x, z));
		ChunkStatus estado = zona == null ? null : zona.getPersistedStatus();
		return estado == null ? !zonas.calvoscraft$guardadoEntero(new ChunkPos(x, z)) : estado != ChunkStatus.FULL;
	}

	/** @return un trozo sin nada, en el que tampoco se puede poner nada */
	public static LevelChunk vacio(ServerLevel nivel, int x, int z) {
		if (vacio == null || vacio.getLevel() != nivel || vacio.getPos().x() != x || vacio.getPos().z() != z) {
			vacio = new EmptyLevelChunk(nivel, new ChunkPos(x, z), nivel.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS));
		}
		return vacio;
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
