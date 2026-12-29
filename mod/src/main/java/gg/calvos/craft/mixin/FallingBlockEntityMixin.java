package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.ciudad.Plano;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** La arena que cae en la zona de otro se suelta como objeto, no se queda puesta. */
@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin {
	@Shadow
	public abstract BlockPos getStartPos();

	@WrapOperation(
		method = "tick",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z")
	)
	private boolean calvoscraft$enSuZona(Level nivel, BlockPos pos, BlockState bloque, Operation<Boolean> original) {
		return Plano.mismaZona(nivel, this.getStartPos(), pos) && original.call(nivel, pos, bloque);
	}
}
