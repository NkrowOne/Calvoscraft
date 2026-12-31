package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Propio;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Las armas especiales no se rompen. */
@Mixin(ItemStack.class)
abstract class DesgasteMixin {
	@ModifyVariable(method = "applyDamage", at = @At("HEAD"), argsOnly = true)
	private int calvoscraft$aguanta(int dano) {
		return Propio.aguanta((ItemStack) (Object) this, dano);
	}
}
