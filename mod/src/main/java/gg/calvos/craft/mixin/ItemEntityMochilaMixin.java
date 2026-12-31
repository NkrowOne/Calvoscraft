package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Mochila;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Con la mejora, lo que se recoge del suelo va primero a la mochila puesta, y lo que no quepa, al inventario. */
@Mixin(ItemEntity.class)
abstract class ItemEntityMochilaMixin {
	@WrapOperation(method = "playerTouch", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
	private boolean calvoscraft$aLaMochila(Inventory inventario, ItemStack que, Operation<Boolean> original) {
		boolean algo = inventario.player instanceof ServerPlayer j && Mochila.recoger(j, que);
		return que.isEmpty() ? algo : original.call(inventario, que) || algo;
	}
}
