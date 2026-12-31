package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Para saber qué zonas impiden apagar el servidor, guardar poco a poco las demás y ver a quién se envía cada entidad. */
@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
	@Accessor("updatingChunkMap")
	Long2ObjectLinkedOpenHashMap<ChunkHolder> calvoscraft$zonas();

	@Accessor("pendingUnloads")
	Long2ObjectLinkedOpenHashMap<ChunkHolder> calvoscraft$porSoltar();

	@Accessor("visibleChunkMap")
	Long2ObjectLinkedOpenHashMap<ChunkHolder> calvoscraft$visibles();

	@Invoker("saveChunkIfNeeded")
	boolean calvoscraft$guardar(ChunkHolder zona, long ahora);

	@Invoker("isExistingChunkFull")
	boolean calvoscraft$guardadoEntero(ChunkPos zona);

	@Accessor("entityMap")
	Int2ObjectMap<?> calvoscraft$seguidas();
}
