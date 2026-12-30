package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Las bolas de fuego no prenden nada en la ciudad ni en las bases protegidas. */
@Mixin(SmallFireball.class)
abstract class SmallFireballMixin {
	@WrapOperation(
		method = "onHitBlock",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z")
	)
	private boolean calvoscraft$sinFuego(Level nivel, BlockPos pos, BlockState fuego, Operation<Boolean> original) {
		return !Proteccion.guardada(nivel, pos.getX(), pos.getZ()) && original.call(nivel, pos, fuego);
	}
}
