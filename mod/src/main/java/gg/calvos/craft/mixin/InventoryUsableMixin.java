package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.cliente.Disfraces;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** El libro de recetas no cuenta como papel, palos y demás los objetos propios del servidor que llegan disfrazados de ellos. */
@Mixin(Inventory.class)
abstract class InventoryUsableMixin {
	@ModifyReturnValue(method = "isUsableForCrafting", at = @At("RETURN"))
	private static boolean calvoscraft$sinDisfraces(boolean vale, ItemStack s) {
		return vale && !Disfraces.es(s);
	}
}
