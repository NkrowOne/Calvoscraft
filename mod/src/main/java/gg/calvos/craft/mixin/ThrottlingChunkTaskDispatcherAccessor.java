package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lo cambia otro hilo: desde el del juego, solo se puede preguntar si está vacío. */
@Mixin(ThrottlingChunkTaskDispatcher.class)
public interface ThrottlingChunkTaskDispatcherAccessor {
	@Accessor("chunkPositionsInExecution")
	LongSet calvoscraft$enCurso();
}
