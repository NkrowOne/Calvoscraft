package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Rehechos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** FallingTree tala el resto del árbol sin avisar a los demás mods: los troncos puestos por un jugador tampoco cuentan así. */
@Pseudo
@Mixin(targets = "fr.rakambda.fallingtree.fabric.common.wrapper.BlockWrapper")
abstract class ArbolEnteroMixin {
	@WrapOperation(
		method = "playerDestroy",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V"
		)
	)
	private void calvoscraft$apuntar(BlockState estado, Level nivel, BlockPos pos, BlockEntity be, Entity quien, ItemStack con, Operation<Void> original) {
		original.call(estado, nivel, pos, be, quien, con);
		if (nivel instanceof ServerLevel n && quien instanceof ServerPlayer j) {
			Rehechos.roto(n, j, pos, estado);
		}
	}
}
