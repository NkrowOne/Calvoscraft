package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
abstract class FireBlockMixin {
	/** En la ciudad el fuego no se propaga ni quema; las chimeneas decorativas siguen encendidas. */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinIncendios(BlockState estado, ServerLevel nivel, BlockPos pos, RandomSource azar, CallbackInfo ci) {
		if (Proteccion.ciudad(nivel, pos.getX(), pos.getZ())) {
			ci.cancel();
		}
	}
}
