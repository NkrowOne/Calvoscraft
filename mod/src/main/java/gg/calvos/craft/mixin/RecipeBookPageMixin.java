package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import gg.calvos.craft.cliente.Libro;
import gg.calvos.craft.cliente.Recipiente;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Las páginas del libro de recetas: el número lo escribe Libro, y se pasan también con la rueda del ratón. */
@Mixin(RecipeBookPage.class)
abstract class RecipeBookPageMixin implements Libro.Paginas {
	@Shadow
	private List<RecipeCollection> recipeCollections;
	@Shadow
	private ImageButton forwardButton;
	@Shadow
	private ImageButton backButton;
	@Shadow
	private int totalPages;
	@Shadow
	private int currentPage;

	@Shadow
	private void updateButtonsForPage() {
		throw new AssertionError();
	}

	@Override
	public int calvoscraft$cuantas() {
		return this.recipeCollections.size();
	}

	@Override
	public int calvoscraft$pagina() {
		return this.currentPage;
	}

	@Override
	public int calvoscraft$total() {
		return this.totalPages;
	}

	@Override
	public AbstractWidget calvoscraft$antes() {
		return this.backButton;
	}

	@Override
	public AbstractWidget calvoscraft$despues() {
		return this.forwardButton;
	}

	@Override
	public void calvoscraft$pasar(int cuantas) {
		int nueva = Math.clamp(this.currentPage + cuantas, 0, Math.max(0, this.totalPages - 1));
		if (nueva != this.currentPage) {
			this.currentPage = nueva;
			this.updateButtonsForPage();
		}
	}

	@WrapWithCondition(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private boolean calvoscraft$numero(GuiGraphicsExtractor g, Font letra, Component texto, int x, int y, int color) {
		return !Recipiente.hay();
	}
}
