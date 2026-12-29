package gg.calvos.craft.mixin;

import gg.calvos.craft.ciudad.Plano;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un dispensador en el borde de una parcela no echa lava, agua ni bloques en la de al lado. */
@Mixin({DispenserBlock.class, DropperBlock.class})
abstract class DispenserBlockMixin {
	@Inject(method = "dispenseFrom", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$enSuZona(ServerLevel nivel, BlockState estado, BlockPos pos, CallbackInfo ci) {
		if (!Plano.mismaZona(nivel, pos, pos.relative(estado.getValue(DispenserBlock.FACING)))) {
			ci.cancel();
		}
	}
}
