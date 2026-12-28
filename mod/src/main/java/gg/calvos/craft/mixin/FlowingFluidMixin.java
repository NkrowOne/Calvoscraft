package gg.calvos.craft.mixin;

import gg.calvos.craft.ciudad.Plano;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
abstract class FlowingFluidMixin {
	/** El agua o la lava de una parcela no sale a la calle ni a la del vecino. */
	@Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinDerrames(LevelAccessor nivel, BlockPos pos, BlockState estado, Direction dir, FluidState destino, CallbackInfo ci) {
		if (dir.getAxis().isHorizontal() && nivel instanceof ServerLevel s && s.dimension() == Level.OVERWORLD) {
			BlockPos origen = pos.relative(dir.getOpposite());
			if (Plano.zona(pos.getX(), pos.getZ()) != Plano.zona(origen.getX(), origen.getZ())) {
				ci.cancel();
			}
		}
	}
}
