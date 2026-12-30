package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.juego.Bases;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BlockUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.PortalForcer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Volver del Nether no puede abrir un portal en mitad de una calle o de la parcela de otro: se abre fuera del muro. Tampoco en una base ajena. */
@Mixin(NetherPortalBlock.class)
abstract class NetherPortalBlockMixin {
	@WrapOperation(
		method = "getExitPortal",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/portal/PortalForcer;findClosestPortalPosition(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/level/border/WorldBorder;)Ljava/util/Optional;")
	)
	private Optional<BlockPos> calvoscraft$buscarFuera(
		PortalForcer yo, BlockPos cerca, boolean alNether, WorldBorder borde, Operation<Optional<BlockPos>> original, @Local(argsOnly = true) ServerLevel destino, @Local(argsOnly = true) Entity quien
	) {
		Optional<BlockPos> portal = original.call(yo, cerca, alNether, borde);
		if (destino.dimension() != Level.OVERWORLD) {
			return portal;
		}
		if (portal.isEmpty()) {
			portal = original.call(yo, Plano.fuera(cerca), alNether, borde);
		}
		Player j = calvoscraft$jugador(quien);
		if (j != null && portal.isPresent() && Bases.ajeno(destino, portal.get(), j)) {
			portal = original.call(yo, Bases.fuera(destino, Plano.fuera(cerca), j), alNether, borde).filter(p -> !Bases.ajeno(destino, p, j));
		}
		return portal;
	}

	@WrapOperation(
		method = "getExitPortal",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/portal/PortalForcer;createPortal(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction$Axis;)Ljava/util/Optional;")
	)
	private Optional<BlockUtil.FoundRectangle> calvoscraft$abrirFuera(
		PortalForcer yo, BlockPos cerca, Direction.Axis eje, Operation<Optional<BlockUtil.FoundRectangle>> original, @Local(argsOnly = true) ServerLevel destino, @Local(argsOnly = true) Entity quien
	) {
		if (destino.dimension() != Level.OVERWORLD) {
			return original.call(yo, cerca, eje);
		}
		Player j = calvoscraft$jugador(quien);
		return original.call(yo, j == null ? Plano.fuera(cerca) : Bases.fuera(destino, Plano.fuera(cerca), j), eje);
	}

	/** Quien cruza, a pie o montado. */
	@Unique
	private static Player calvoscraft$jugador(Entity e) {
		return e instanceof Player j ? j : e.getControllingPassenger() instanceof Player j ? j : null;
	}
}
