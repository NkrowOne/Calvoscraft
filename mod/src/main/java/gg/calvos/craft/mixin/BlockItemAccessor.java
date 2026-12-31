package gg.calvos.craft.mixin;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BlockItem.class)
public interface BlockItemAccessor {
	/** Cómo quedaría el bloque, o null si ahí no cabe o no se sostiene. */
	@Invoker("getPlacementState")
	BlockState calvoscraft$comoQuedaria(BlockPlaceContext donde);
}
