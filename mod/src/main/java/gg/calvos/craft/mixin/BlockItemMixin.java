package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nadie coloca bloques donde no puede construir, ni en la franja que rodea la muralla. */
@Mixin(BlockItem.class)
abstract class BlockItemMixin {
	@Shadow
	public abstract Block getBlock();

	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dondePuede(BlockPlaceContext donde, CallbackInfoReturnable<InteractionResult> cir) {
		if (Proteccion.impideColocar(donde, this.getBlock())) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
