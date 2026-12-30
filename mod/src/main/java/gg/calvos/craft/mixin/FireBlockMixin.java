package gg.calvos.craft.mixin;

import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.juego.Carga;
import gg.calvos.craft.juego.Parcelas;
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
	/** En la ciudad y en el globo de carga el fuego no se propaga ni quema. Las chimeneas y lo que enciende cada uno en su parcela siguen; lo demás se apaga. */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinIncendios(BlockState estado, ServerLevel nivel, BlockPos pos, RandomSource azar, CallbackInfo ci) {
		if (Carga.protege(nivel, pos)) {
			ci.cancel();
			nivel.removeBlock(pos, false);
		} else if (Proteccion.ciudad(nivel, pos.getX(), pos.getZ())) {
			ci.cancel();
			if (Parcelas.titulo(Plano.zona(pos.getX(), pos.getZ())) == null && !nivel.getBlockState(pos.below()).is(nivel.dimensionType().infiniburn()) && !Boceto.fuego(pos)) {
				nivel.removeBlock(pos, false);
			}
		}
	}
}
