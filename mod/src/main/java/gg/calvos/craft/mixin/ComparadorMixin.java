package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Cuando cambia lo que guarda un bloque, el juego busca comparadores a uno y a dos bloques de cada lado. Si alguno de ellos
 * caía en un trozo que aún se estaba creando, el servidor entero esperaba a que se terminara. Ahora no lo mira, como ya hace el
 * juego con los trozos sin cargar.
 */
@Mixin(Level.class)
abstract class ComparadorMixin {
	@WrapOperation(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState calvoscraft$listo(Level nivel, BlockPos p, Operation<BlockState> mirar) {
		if (nivel instanceof ServerLevel mundo && mundo.getServer().isSameThread()
			&& mundo.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(p.getX()), SectionPos.blockToSectionCoord(p.getZ())) == null) {
			return Blocks.AIR.defaultBlockState();
		}
		return mirar.call(nivel, p);
	}
}
