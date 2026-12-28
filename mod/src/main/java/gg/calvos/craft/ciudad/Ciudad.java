package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import gg.calvos.craft.juego.Carteles;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Coloca la ciudad al generar el mundo, chunk a chunk. */
public final class Ciudad {
	private static final BlockState CARTEL = Boceto.bloque("minecraft:pale_oak_sign[rotation=0]");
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

	/** Justo por fuera de una parcela: ahí va el muro que marca su límite bajo tierra. */
	private static boolean limite(int x, int z) {
		if (Plano.parcelaEn(x, z) != null) {
			return false;
		}
		for (int i = -1; i <= 1; i++) {
			for (int k = -1; k <= 1; k++) {
				if (Plano.parcelaEn(x + i, z + k) != null) {
					return true;
				}
			}
		}
		return false;
	}

	public static void construir(WorldGenLevel nivel, ChunkPos chunk) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
			for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
				if (limite(x, z)) {
					// El boceto acaba en yMin; el muro sigue hasta la roca madre.
					for (int y = nivel.getMinY() + 5; y < Boceto.yMin(); y++) {
						nivel.setBlock(pos.set(x, y, z), Math.floorMod(y, 5) == 0 ? FRANJA : LIMITE, 2);
					}
				}
				for (int y = Boceto.yMin(); y < Boceto.yFin(); y++) {
					BlockState b = Boceto.en(x, y, z);
					if (nivel.getBlockState(pos.set(x, y, z)) != b) {
						nivel.setBlock(pos, b, 2);
					}
				}
			}
		}
		for (Plano.Parcela p : Plano.PARCELAS) {
			if (chunk.contains(p.cartel())) {
				nivel.setBlock(p.cartel(), CARTEL, 2);
				Carteles.escribir(nivel, p, null);
			}
		}
	}

	public static Vec3 centroPortal(int lado) {
		return lado < 0 ? PORTAL_PARCELA : PORTAL_SALVAJE;
	}

	public static int portalEn(double x, double y, double z) {
		for (int lado = -1; lado <= 1; lado += 2) {
			Vec3 c = centroPortal(lado);
			if (Math.abs(x - c.x) < 3 && Math.abs(z - c.z) < 0.9 && y > c.y - 1 && y < c.y + 7) {
				return lado;
			}
		}
		return 0;
	}
}
