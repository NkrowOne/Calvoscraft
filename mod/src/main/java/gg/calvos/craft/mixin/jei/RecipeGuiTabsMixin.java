package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import java.util.List;
import mezz.jei.common.input.IInputTarget;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.PageNavigation;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import mezz.jei.gui.recipes.RecipeGuiTab;
import mezz.jei.gui.recipes.RecipeGuiTabs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las clases de receta van dentro de la ventana, en la franja de debajo de la cabecera, y solo si hay más de una. */
@Pseudo
@Mixin(value = RecipeGuiTabs.class, remap = false)
abstract class RecipeGuiTabsMixin {
	@Shadow @Final private IRecipeGuiLogic recipeGuiLogic;
	@Shadow @Final private List<RecipeGuiTab> tabs;
	@Shadow @Final private PageNavigation pageNavigation;
	@Shadow private IInputTarget inputHandler;
	@Shadow private ImmutableRect2i area;

	@ModifyVariable(method = "initLayout", at = @At("HEAD"), argsOnly = true)
	private ImmutableRect2i calvoscraft$meter(ImmutableRect2i ventana) {
		return Recetario.activo() ? Recetario.clases(this.recipeGuiLogic.getRecipeCategories().size()) : ventana;
	}

	@ModifyArg(method = "initLayout", at = @At(value = "INVOKE", target = "Lmezz/jei/gui/PageNavigation;updateBounds(Lmezz/jei/common/util/ImmutableRect2i;)V"))
	private ImmutableRect2i calvoscraft$flechas(ImmutableRect2i suyas) {
		return Recetario.activo() ? Recetario.hojas() : suyas;
	}

	@Inject(method = "updateLayout", at = @At("TAIL"))
	private void calvoscraft$una(CallbackInfo ci) {
		if (Recetario.activo()) {
			if (this.recipeGuiLogic.getRecipeCategories().size() < 2) {
				this.tabs.clear();
				this.area = ImmutableRect2i.EMPTY;
				this.inputHandler = this.pageNavigation.createInputHandler();
			}
			Recetario.aLaVista(this.tabs.size());
		}
	}

	@Inject(method = "draw", at = @At("HEAD"))
	private void calvoscraft$raton(Minecraft mc, GuiGraphicsExtractor g, int x, int y, float parte, CallbackInfo ci) {
		Recetario.raton(x, y);
	}
}
