package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Libro;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las clases de receta del libro, dentro de su ventana. */
@Mixin(RecipeBookTabButton.class)
abstract class RecipeBookTabButtonMixin extends ImageButton {
	@Shadow
	@Final
	private RecipeBookComponent.TabInfo tabInfo;
	@Shadow
	private boolean selected;

	RecipeBookTabButtonMixin(int x, int y, int w, int h, WidgetSprites dibujos, OnPress alPulsar) {
		super(x, y, w, h, dibujos, alPulsar);
	}

	@Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dentro(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		if (Recipiente.hay()) {
			Libro.clase(g, this.getX(), this.getY(), this.tabInfo.primaryIcon(), this.selected, this.isHoveredOrFocused());
			ci.cancel();
		}
	}
}
