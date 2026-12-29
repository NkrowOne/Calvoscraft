package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.ciudad.Plano;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BlockUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.PortalForcer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Volver del Nether no puede abrir un portal en mitad de una calle o de la parcela de otro: se abre fuera del muro. */
@Mixin(NetherPortalBlock.class)
abstract class NetherPortalBlockMixin {
	@WrapOperation(
		method = "getExitPortal",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/portal/PortalForcer;findClosestPortalPosition(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/level/border/WorldBorder;)Ljava/util/Optional;")
	)
	private Optional<BlockPos> calvoscraft$buscarFuera(
		PortalForcer yo, BlockPos cerca, boolean alNether, WorldBorder borde, Operation<Optional<BlockPos>> original, @Local(argsOnly = true) ServerLevel destino
	) {
		Optional<BlockPos> portal = original.call(yo, cerca, alNether, borde);
		return portal.isPresent() || destino.dimension() != Level.OVERWORLD ? portal : original.call(yo, Plano.fuera(cerca), alNether, borde);
	}

	@WrapOperation(
		method = "getExitPortal",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/portal/PortalForcer;createPortal(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction$Axis;)Ljava/util/Optional;")
	)
	private Optional<BlockUtil.FoundRectangle> calvoscraft$abrirFuera(
		PortalForcer yo, BlockPos cerca, Direction.Axis eje, Operation<Optional<BlockUtil.FoundRectangle>> original, @Local(argsOnly = true) ServerLevel destino
	) {
		return original.call(yo, destino.dimension() == Level.OVERWORLD ? Plano.fuera(cerca) : cerca, eje);
	}
}
