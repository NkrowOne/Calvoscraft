package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Crecer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lo que crece solo no sale de su zona. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Inject(method = "randomTick", at = @At("HEAD"))
	private void calvoscraft$empieza(ServerLevel nivel, BlockPos pos, RandomSource azar, CallbackInfo ci) {
		Crecer.desde(nivel, pos);
	}

	@Inject(method = "randomTick", at = @At("RETURN"))
	private void calvoscraft$acaba(ServerLevel nivel, BlockPos pos, RandomSource azar, CallbackInfo ci) {
		Crecer.fin();
	}
}
