package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.cliente.Libro;
import gg.calvos.craft.cliente.Recipiente;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cada receta del libro: se distingue la que se puede hacer, la que tiene el ratón encima y la que tiene más de una manera. */
@Mixin(RecipeButton.class)
abstract class RecipeButtonMixin extends AbstractWidget {
	@Shadow
	private RecipeCollection collection;

	RecipeButtonMixin(int x, int y, int w, int h, Component texto) {
		super(x, y, w, h, texto);
	}

	@Shadow
	private boolean hasMultipleRecipes() {
		throw new AssertionError();
	}

	@Inject(method = "extractWidgetRenderState", at = @At("TAIL"))
	private void calvoscraft$estado(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		if (Recipiente.hay()) {
			Libro.casilla(g, this.getX(), this.getY(), this.collection.hasCraftable(), this.hasMultipleRecipes(), this.isHoveredOrFocused());
		}
	}

	@ModifyReturnValue(method = "getTooltipText", at = @At("RETURN"))
	private List<Component> calvoscraft$consejo(List<Component> l) {
		if (Recipiente.hay()) {
			l.add(Libro.consejo(this.collection.hasCraftable()));
		}
		return l;
	}
}
