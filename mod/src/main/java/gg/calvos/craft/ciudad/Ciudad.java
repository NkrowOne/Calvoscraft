package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Coloca la ciudad al generar el mundo, chunk a chunk. */
public final class Ciudad {
	/** -1 = tu parcela, 1 = mundo salvaje. */
	private static final Vec3 PORTAL_PARCELA = punto("portal_parcela");
	private static final Vec3 PORTAL_SALVAJE = punto("portal_salvaje");

	private static final BlockState LIMITE = Boceto.bloque("minecraft:smooth_stone");
	private static final BlockState FRANJA = Boceto.bloque("minecraft:light_blue_concrete");

	private Ciudad() {
	}

	private static Vec3 punto(String clave) {
		JsonObject o = Boceto.DATOS.getAsJsonObject(clave);
		return new Vec3(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
	}

	public static boolean ocupa(ChunkPos c) {
		return Boceto.cubre(c.getMiddleBlockX(), c.getMiddleBlockZ());
	}

	/** Zona sin aldeas ni otras estructuras. */
	public static boolean cercaDeCiudad(ChunkPos c) {
		return Plano.radio(c.getMiddleBlockX(), c.getMiddleBlockZ()) < Plano.MEZCLA;
	}

	/** La parcela que tiene su límite en esa columna, justo por fuera, o null: ahí va el muro que lo marca bajo tierra. */
	static Plano.Parcela limite(int x, int z) {
		if (Plano.parcelaEn(x, z) != null) {
			return null;
		}
		for (int i = -1; i <= 1; i++) {
			for (int k = -1; k <= 1; k++) {
				Plano.Parcela p = Plano.parcelaEn(x + i, z + k);
				if (p != null) {
					return p;
				}
			}
		}
		return null;
	}

	/** El muro del límite de una parcela por debajo del dibujo. */
	static BlockState muro(int y) {
		return Math.floorMod(y, 5) == 0 ? FRANJA : LIMITE;
	}

	public static void construir(WorldGenLevel nivel, ChunkPos chunk) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
			for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
				if (limite(x, z) != null) {
					// El boceto acaba en yMin; el muro sigue hasta la roca madre.
					for (int y = nivel.getMinY() + 5; y < Boceto.yMin(); y++) {
						nivel.setBlock(pos.set(x, y, z), muro(y), 2);
					}
				}
				for (int y = nivel.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1; y >= Boceto.yFin(); y--) {
					nivel.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
				}
				for (int y = Boceto.yMin(); y < Boceto.yFin(); y++) {
					BlockState b = Boceto.en(x, y, z);
					if (nivel.getBlockState(pos.set(x, y, z)) != b) {
						nivel.setBlock(pos, b, 2);
					}
				}
			}
		}
	}

	public static Vec3 centroPortal(int lado) {
		return lado < 0 ? PORTAL_PARCELA : PORTAL_SALVAJE;
	}

	public static int portalEn(double x, double y, double z) {
		for (int lado = -1; lado <= 1; lado += 2) {
			Vec3 c = centroPortal(lado);
			if (Math.abs(x - c.x) < 1.5 && Math.abs(z - c.z) < 0.9 && y > c.y - 1 && y < c.y + 3) {
				return lado;
			}
		}
		return 0;
	}
}
