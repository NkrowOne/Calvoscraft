package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.MenusPropios;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El cofre gris de Minecraft no va debajo de los menús dibujados: asomaría en los que terminan antes. */
@Mixin(ContainerScreen.class)
abstract class ContainerScreenMixin {
	@Inject(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", shift = At.Shift.AFTER), cancellable = true)
	private void calvoscraft$sinCofre(GuiGraphicsExtractor g, int x, int y, float parcial, CallbackInfo ci) {
		if (MenusPropios.es((ContainerScreen) (Object) this)) {
			ci.cancel();
		}
	}
}
