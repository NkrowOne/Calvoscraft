package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** De visita no se pisotean los cultivos de otro. */
@Mixin(FarmlandBlock.class)
abstract class FarmlandBlockMixin {
	@Inject(method = "turnToBaseBlock", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinPisotear(Entity quien, BlockState estado, Level nivel, BlockPos pos, CallbackInfo ci) {
		if (quien != null && !Proteccion.puedeRomper(quien, nivel, pos)) {
			ci.cancel();
		}
	}
}
