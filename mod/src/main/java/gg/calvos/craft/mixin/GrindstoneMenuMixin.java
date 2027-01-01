package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Armas;
import gg.calvos.craft.juego.Personales;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** La piedra de afilar quita los encantamientos a un arma especial o personal, pero no la repara juntándola con otra. */
@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
	@ModifyReturnValue(method = "computeResult", at = @At("RETURN"))
	private ItemStack calvoscraft$enElTaller(ItemStack sale, ItemStack una, ItemStack otra) {
		return !una.isEmpty() && !otra.isEmpty() && (Armas.dueno(una) != null || Armas.dueno(otra) != null || Personales.es(una) || Personales.es(otra)) ? ItemStack.EMPTY : sale;
	}
}
