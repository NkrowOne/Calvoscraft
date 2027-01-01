package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Armas;
import gg.calvos.craft.juego.Personales;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Las armas especiales y las personales tampoco se juntan en la mesa de trabajo: su mantenimiento se hace en el taller. */
@Mixin(RepairItemRecipe.class)
abstract class RepairItemRecipeMixin {
	@ModifyReturnValue(method = "canCombine", at = @At("RETURN"))
	private static boolean calvoscraft$enElTaller(boolean valen, ItemStack una, ItemStack otra) {
		return valen && Armas.dueno(una) == null && Armas.dueno(otra) == null && !Personales.es(una) && !Personales.es(otra);
	}
}
