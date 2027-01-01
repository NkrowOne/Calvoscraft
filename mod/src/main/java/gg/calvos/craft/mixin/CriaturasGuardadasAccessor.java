package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.Consumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.entity.Visibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PersistentEntitySectionManager.class)
public interface CriaturasGuardadasAccessor {
	@Accessor("chunkVisibility")
	Long2ObjectMap<Visibility> calvoscraft$visibles();

	@Invoker("getAllChunksToSave")
	LongSet calvoscraft$porGuardar();

	@Invoker("storeChunkSections")
	boolean calvoscraft$guardar(long zona, Consumer<Entity> alGuardar);

	@Invoker("processChunkUnload")
	boolean calvoscraft$soltar(long zona);
}
