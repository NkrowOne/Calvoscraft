package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.juego.Rehechos;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Mover con un pistón un bloque puesto por un jugador no lo convierte en uno del mundo. */
@Mixin(PistonBaseBlock.class)
abstract class PistonBaseBlockMixin {
	@WrapOperation(method = "moveBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"))
	private boolean calvoscraft$apuntar(PistonStructureResolver cuales, Operation<Boolean> original, @Local(argsOnly = true) Level nivel) {
		boolean puede = original.call(cuales);
		if (puede && nivel instanceof ServerLevel n) {
			Rehechos.movidos(n, List.copyOf(cuales.getToPush()), cuales.getPushDirection());
		}
		return puede;
	}
}
