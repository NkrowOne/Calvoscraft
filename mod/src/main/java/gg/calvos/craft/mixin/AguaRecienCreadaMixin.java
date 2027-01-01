package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.Terreno;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Al terminar de crear un trozo, el juego hace correr el agua y la lava. Si el jugador ya se ha alejado, el trozo de al lado
 * puede haberse descargado, y el servidor entero esperaba a tenerlo otra vez. En ese caso, correrán cuando vuelva a estar.
 */
@Mixin(LevelChunk.class)
abstract class AguaRecienCreadaMixin {
	/** Lo que mira el agua a su alrededor para saber hacia dónde va. */
	private static final double ALCANCE = 6;

	@WrapOperation(
		method = "postProcessGeneration",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V")
	)
	private void calvoscraft$siHaySitio(FluidState agua, ServerLevel nivel, BlockPos p, BlockState bloque, Operation<Void> correr) {
		if (Terreno.hay(nivel, p.getX(), p.getZ(), ALCANCE)) {
			correr.call(agua, nivel, p, bloque);
		} else {
			nivel.scheduleTick(p, agua.getType(), agua.getType().getTickDelay(nivel));
		}
	}
}
