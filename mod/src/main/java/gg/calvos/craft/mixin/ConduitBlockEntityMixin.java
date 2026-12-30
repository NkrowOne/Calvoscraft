package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Obra;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ConduitBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los canalizadores de las parcelas son decorativos, como los faros. */
@Mixin(ConduitBlockEntity.class)
abstract class ConduitBlockEntityMixin {
	@Inject(method = "applyEffects", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$soloLuz(Level nivel, BlockPos pos, List<BlockPos> marco, CallbackInfo ci) {
		if (Obra.parcela(nivel, pos)) {
			ci.cancel();
		}
	}
}
