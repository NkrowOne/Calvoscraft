package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StonecutterScreen.class)
abstract class StonecutterScreenMixin {
	/** La lista de formas, corrida para que quepa su barra sin salirse de su recuadro. */
	@ModifyExpressionValue(method = {"extractBackground", "extractTooltip", "mouseClicked"}, at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/inventory/StonecutterScreen;leftPos:I"))
	private int calvoscraft$lista(int x) {
		return x + Recipiente.correLista((Screen) (Object) this);
	}
}
