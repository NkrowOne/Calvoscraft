package gg.calvos.craft.mixin;

import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.juego.Crecer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lo que crece solo no sale de su zona, y la hiedra de los edificios de la ciudad se queda como está dibujada. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$empieza(ServerLevel nivel, BlockPos pos, RandomSource azar, CallbackInfo ci) {
		if (((BlockState) (Object) this).is(Blocks.VINE) && nivel.dimension() == Level.OVERWORLD && Plano.zona(pos.getX(), pos.getZ()) == 0) {
			ci.cancel();
			return;
		}
		Crecer.desde(nivel, pos);
	}

	@Inject(method = "randomTick", at = @At("RETURN"))
	private void calvoscraft$acaba(ServerLevel nivel, BlockPos pos, RandomSource azar, CallbackInfo ci) {
		Crecer.fin();
	}
}
