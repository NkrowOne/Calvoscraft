package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Creativo;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** La lista del modo creativo, con más filas (cliente/Creativo.java). */
@Mixin(CreativeModeInventoryScreen.ItemPickerMenu.class)
abstract class ItemPickerMenuMixin {
	@ModifyExpressionValue(method = "<init>", at = @At(value = "CONSTANT", args = "intValue=5"))
	private int calvoscraft$alAbrir(int cinco) {
		return Creativo.contar();
	}

	@ModifyExpressionValue(method = {"calculateRowCount", "scrollTo"}, at = @At(value = "CONSTANT", args = "intValue=5"))
	private int calvoscraft$filas(int cinco) {
		return Creativo.filas();
	}

	@ModifyExpressionValue(method = "canScroll", at = @At(value = "CONSTANT", args = "intValue=45"))
	private int calvoscraft$caben(int cuantos) {
		return 9 * Creativo.filas();
	}
}
