package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Marco;
import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las listas de las pantallas que no son nuestras: su fondo es la ventana que las rodea (Marco), y la fila elegida lleva el borde dorado. */
@Mixin(AbstractSelectionList.class)
abstract class ListaConPielMixin {
	@Inject(method = {"extractListBackground", "extractListSeparators"}, at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinFondo(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (Piel.activa()) {
			ci.cancel();
		}
	}

	@Inject(method = "extractSelection", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$elegida(GuiGraphicsExtractor g, @Coerce Object cual, int borde, CallbackInfo ci) {
		if (cual instanceof LayoutElement fila && Marco.elegida(g, fila.getX(), fila.getY(), fila.getWidth(), fila.getHeight())) {
			ci.cancel();
		}
	}
}
