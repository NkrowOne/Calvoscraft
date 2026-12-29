package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El huevo de dragón se queda donde lo han puesto: al tocarlo podría acabar en la calle. */
@Mixin(DragonEggBlock.class)
abstract class DragonEggBlockMixin {
	@Inject(method = "teleport", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$quieto(BlockState estado, Level nivel, BlockPos pos, CallbackInfo ci) {
		if (Proteccion.ciudad(nivel, pos.getX(), pos.getZ())) {
			ci.cancel();
		}
	}
}
