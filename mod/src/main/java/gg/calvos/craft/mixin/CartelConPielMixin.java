package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** El título de la pantalla en la que se escribe un cartel, con la letra de su botón. Lo que se escribe lleva la del mundo. */
@Mixin(AbstractSignEditScreen.class)
abstract class CartelConPielMixin {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void calvoscraft$titulo(GuiGraphicsExtractor g, Font letra, Component titulo, int x, int y, int color, Operation<Void> original) {
		boolean si = Piel.entraEnBoton();
		try {
			original.call(g, letra, titulo, x, y, color);
		} finally {
			Piel.sale(si);
		}
	}
}
