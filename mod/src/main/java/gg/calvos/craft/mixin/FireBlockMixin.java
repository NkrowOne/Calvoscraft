package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Crecer;
import gg.calvos.craft.juego.Bases;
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
	/** El de fuera de una base no prende ni quema dentro, ni al revés. */
	@WrapMethod(method = "tick")
	private void calvoscraft$enSuZona(BlockState estado, ServerLevel nivel, BlockPos pos, RandomSource azar, Operation<Void> original) {
		Crecer.enSuZona(nivel, pos, () -> original.call(estado, nivel, pos, azar));
	}

	/** En la ciudad y en el globo de carga el fuego no se propaga ni quema. Las chimeneas y lo que enciende cada uno en su parcela siguen; lo demás se apaga. */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinIncendios(BlockState estado, ServerLevel nivel, BlockPos pos, RandomSource azar, CallbackInfo ci) {
		if (Carga.protege(nivel, pos)) {
			ci.cancel();
			nivel.removeBlock(pos, false);
		} else if (Bases.hay(nivel, pos.getX(), pos.getZ())) {
			ci.cancel(); // En una base, las chimeneas siguen encendidas y no queman nada.
		} else if (Proteccion.ciudad(nivel, pos.getX(), pos.getZ())) {
			ci.cancel();
			if (Parcelas.titulo(Plano.zona(pos.getX(), pos.getZ())) == null && !nivel.getBlockState(pos.below()).is(nivel.dimensionType().infiniburn()) && !Boceto.fuego(pos)) {
				nivel.removeBlock(pos, false);
			}
		}
	}
}
