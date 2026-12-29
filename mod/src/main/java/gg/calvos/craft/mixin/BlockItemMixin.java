package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Alrededor de la muralla queda una franja en la que no se colocan bloques. */
@Mixin(BlockItem.class)
abstract class BlockItemMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$lejosDeLaCiudad(BlockPlaceContext donde, CallbackInfoReturnable<InteractionResult> cir) {
		if (Proteccion.franja(donde.getPlayer(), donde.getClickedPos())) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
