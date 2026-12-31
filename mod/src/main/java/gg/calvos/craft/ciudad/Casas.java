package gg.calvos.craft.ciudad;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/** Las casas de las aldeas que ya había en el mundo junto a la ciudad: las que pisa el dibujo se retiran enteras y las demás no se tocan. */
final class Casas {
	/** Lo que sobresale de la caja de una casa: aleros, escalones y faroles. */
	static final int ALERO = 1;
	/** Lo que se mira alrededor de una casa para saber cómo era el terreno. */
	private static final int CERCA = 3, LEJOS = 8;

	private Casas() {
	}

	@FunctionalInterface
	interface Altura {
		/** Altura del suelo, o 0 si no se sabe. */
		int en(int x, int z);
	}

	@FunctionalInterface
	interface Columna {
		void ver(BoundingBox casa, int x, int z, int suelo);
	}

	/** Recorre las estructuras que llegan a ese chunk. Una a una porque StructureManager no cuenta las que nacen en zonas a medio generar. */
	static void estructuras(ServerLevel nivel, ChunkAccess chunk, BiConsumer<Structure, StructureStart> ver) {
		chunk.getAllReferences().forEach((estructura, origenes) -> origenes.forEach((long o) -> {
			StructureStart e = nivel.getChunk(ChunkPos.getX(o), ChunkPos.getZ(o), ChunkStatus.STRUCTURE_STARTS).getStartForStructure(estructura);
			if (e != null) {
				ver.accept(estructura, e);
			}
		}));
	}

	/** Las calles de una aldea no cuentan: siguen el terreno y se arreglan con él. */
	static void apuntar(ServerLevel nivel, ChunkAccess chunk, Set<BoundingBox> casas) {
		estructuras(nivel, chunk, (estructura, e) -> {
			if (estructura.step() == GenerationStep.Decoration.SURFACE_STRUCTURES) {
				e.getPieces().forEach(p -> {
					if (p instanceof PoolElementStructurePiece q && q.getElement().getProjection() == StructureTemplatePool.Projection.RIGID) {
						casas.add(p.getBoundingBox());
					}
				});
			}
		});
	}

	static boolean pisada(BoundingBox casa) {
		for (int x = casa.minX() - ALERO; x <= casa.maxX() + ALERO; x++) {
			for (int z = casa.minZ() - ALERO; z <= casa.maxZ() + ALERO; z++) {
				if (Boceto.cubre(x, z)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Para cada columna de esas casas, el suelo que habría sin ellas: el de alrededor, y más el del lado que quede más cerca. */
	static void suelos(Set<BoundingBox> casas, Set<BoundingBox> todas, Altura altura, Columna f) {
		for (BoundingBox casa : casas) {
			if (enterrada(casa, altura)) {
				continue;
			}
			List<int[]> cerco = List.of();
			for (int lejos = CERCA; cerco.isEmpty() && lejos <= LEJOS; lejos++) {
				cerco = cerco(casa, todas, altura, lejos);
			}
			for (int x = casa.minX() - ALERO; x <= casa.maxX() + ALERO; x++) {
				for (int z = casa.minZ() - ALERO; z <= casa.maxZ() + ALERO; z++) {
					double suma = 0.0, peso = 0.0;
					for (int[] c : cerco) {
						double w = 1.0 / ((c[0] - x) * (c[0] - x) + (c[1] - z) * (c[1] - z));
						suma += w * c[2];
						peso += w;
					}
					int suelo = cerco.isEmpty() ? casa.minY() : (int) Math.round(suma / peso);
					if (casa.maxY() > suelo) { // Las que están enterradas no se ven.
						f.ver(casa, x, z, suelo);
					}
				}
			}
		}
	}

	/** Las piezas de una estructura que quedan bajo tierra, como un sótano o una mazmorra: no se ven y no hay nada que retirar. También si no se sabe cómo es el terreno que tienen encima. */
	private static boolean enterrada(BoundingBox casa, Altura altura) {
		int sabidas = 0, cubiertas = 0;
		for (int x = casa.minX(); x <= casa.maxX(); x++) {
			for (int z = casa.minZ(); z <= casa.maxZ(); z++) {
				int y = altura.en(x, z);
				if (y != 0) {
					sabidas++;
					cubiertas += y > casa.maxY() ? 1 : 0;
				}
			}
		}
		return cubiertas * 2 >= sabidas;
	}

	private static List<int[]> cerco(BoundingBox casa, Set<BoundingBox> todas, Altura altura, int lejos) {
		List<int[]> l = new ArrayList<>();
		for (int x = casa.minX() - lejos; x <= casa.maxX() + lejos; x++) {
			for (int z = casa.minZ() - lejos; z <= casa.maxZ() + lejos; z++) {
				if (x > casa.minX() - lejos && x < casa.maxX() + lejos && z > casa.minZ() - lejos && z < casa.maxZ() + lejos) {
					continue;
				}
				int bx = x, bz = z, y = altura.en(x, z);
				if (y != 0 && todas.stream().noneMatch(c -> c.intersects(bx - ALERO, bz - ALERO, bx + ALERO, bz + ALERO))) {
					l.add(new int[] {x, z, y});
				}
			}
		}
		return l;
	}
}
