package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La lava de la ciudad no prende lo que tiene cerca. */
@Mixin(LavaFluid.class)
abstract class LavaFluidMixin {
	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinFuego(ServerLevel nivel, BlockPos pos, FluidState estado, RandomSource azar, CallbackInfo ci) {
		if (Proteccion.ciudad(nivel, pos.getX(), pos.getZ())) {
			ci.cancel();
		}
	}
}
