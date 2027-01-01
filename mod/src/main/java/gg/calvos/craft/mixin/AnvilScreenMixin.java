package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilScreen.class)
abstract class AnvilScreenMixin {
	/** Lo que cuesta lo dicen ya la cabecera y el rótulo de debajo del resultado. */
	@Inject(method = "extractLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AnvilMenu;getCost()I"), cancellable = true)
	private void calvoscraft$coste(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		if (Recipiente.lleva((Screen) (Object) this)) {
			ci.cancel();
		}
	}
}
