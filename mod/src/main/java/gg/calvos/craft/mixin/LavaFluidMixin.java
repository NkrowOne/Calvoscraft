package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Crecer;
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

/** La lava de la ciudad y de las bases protegidas no prende lo que tiene cerca. */
@Mixin(LavaFluid.class)
abstract class LavaFluidMixin {
	@WrapMethod(method = "randomTick")
	private void calvoscraft$enSuZona(ServerLevel nivel, BlockPos pos, FluidState estado, RandomSource azar, Operation<Void> original) {
		Crecer.enSuZona(nivel, pos, () -> original.call(nivel, pos, estado, azar));
	}

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinFuego(ServerLevel nivel, BlockPos pos, FluidState estado, RandomSource azar, CallbackInfo ci) {
		if (Proteccion.guardada(nivel, pos.getX(), pos.getZ())) {
			ci.cancel();
		}
	}
}
