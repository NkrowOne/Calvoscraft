package gg.calvos.craft;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Peces, calamares y ajolotes solo aparecen dentro del agua, pero el juego los intenta poner en cada tic, en cada chunk y a
 * cualquier altura: con muchos jugadores repartidos son la mayoría de los intentos. Aquí se descartan de antemano los que
 * no tienen agua a esa altura en ese chunk ni en los de al lado. Aparecen los mismos y en los mismos sitios.
 */
public final class Acuaticas {
	/** Cada cuántos tics se vuelve a mirar dónde hay agua. */
	private static final int CADA = 100;
	private static Set<MobCategory> soloEnAgua;

	private Acuaticas() {
	}

	/** Lo que recuerda cada chunk: un bit por cada sección, de abajo arriba, con agua en él o en los de al lado. */
	public interface Agua {
		long calvoscraft$agua();

		long calvoscraft$hasta();

		void calvoscraft$agua(long agua, long hasta);
	}

	private static Set<MobCategory> soloEnAgua() {
		if (soloEnAgua == null) {
			Set<MobCategory> estas = EnumSet.of(MobCategory.AXOLOTLS, MobCategory.UNDERGROUND_WATER_CREATURE, MobCategory.WATER_CREATURE, MobCategory.WATER_AMBIENT);
			for (EntityType<?> tipo : BuiltInRegistries.ENTITY_TYPE) {
				if (SpawnPlacements.getPlacementType(tipo) != SpawnPlacementTypes.IN_WATER) {
					estas.remove(tipo.getCategory()); // Un mod podría añadir uno que salga fuera.
				}
			}
			soloEnAgua = estas;
		}
		return soloEnAgua;
	}

	/** Si no hay ninguna posibilidad de que aparezca una criatura de esta clase cerca de esa altura. */
	public static boolean imposible(MobCategory clase, ServerLevel mundo, LevelChunk chunk, int y) {
		if (!soloEnAgua().contains(clase) || chunk.getSectionsCount() > Long.SIZE) {
			return false;
		}
		Agua recuerdo = (Agua) chunk;
		long ahora = mundo.getGameTime();
		if (ahora >= recuerdo.calvoscraft$hasta() || recuerdo.calvoscraft$hasta() > ahora + 2 * CADA) {
			recuerdo.calvoscraft$agua(alrededor(mundo, chunk), ahora + CADA + (chunk.getPos().x() * 31 + chunk.getPos().z() & 31));
		}
		return (recuerdo.calvoscraft$agua() >>> chunk.getSectionIndex(y) & 1) == 0;
	}

	private static long alrededor(ServerLevel mundo, LevelChunk centro) {
		long agua = 0;
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				LevelChunk chunk = x == 0 && z == 0 ? centro : mundo.getChunkSource().getChunkNow(centro.getPos().x() + x, centro.getPos().z() + z);
				if (chunk != null) {
					LevelChunkSection[] secciones = chunk.getSections();
					for (int i = 0; i < secciones.length; i++) {
						if ((agua >>> i & 1) == 0 && secciones[i].hasFluid() && secciones[i].maybeHas(Acuaticas::mojado)) {
							agua |= 1L << i;
						}
					}
				}
			}
		}
		return agua;
	}

	private static boolean mojado(BlockState bloque) {
		return bloque.getFluidState().is(FluidTags.WATER);
	}
}
