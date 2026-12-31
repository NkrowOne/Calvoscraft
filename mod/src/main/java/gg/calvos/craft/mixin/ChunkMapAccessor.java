package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Para saber qué zonas impiden apagar el servidor y a quién se envía cada entidad. */
@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
	@Accessor("updatingChunkMap")
	Long2ObjectLinkedOpenHashMap<ChunkHolder> calvoscraft$zonas();

	@Accessor("pendingUnloads")
	Long2ObjectLinkedOpenHashMap<ChunkHolder> calvoscraft$porSoltar();

	@Accessor("entityMap")
	Int2ObjectMap<?> calvoscraft$seguidas();
}
