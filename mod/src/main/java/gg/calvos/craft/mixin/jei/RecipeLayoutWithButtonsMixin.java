package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recetario;
import java.util.Collection;
import java.util.List;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.gui.elements.IconButton;
import mezz.jei.gui.recipes.RecipeLayoutWithButtons;
import mezz.jei.gui.recipes.RecipeTransferButtonController;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cada receta, en una tarjeta con el nombre de lo que se consigue y el botón que coloca los ingredientes ({@link Recetario}). */
@Pseudo
@Mixin(value = RecipeLayoutWithButtons.class, remap = false)
abstract class RecipeLayoutWithButtonsMixin {
	@Shadow @Final private IRecipeLayoutDrawable<?> recipeLayout;
	@Shadow @Final private RecipeTransferButtonController transferButton;
	@Shadow @Final private List<IconButton> buttons;
	/** Dónde empieza la tarjeta y lo que mide; 0 de ancho si los botones se quedan donde los pone JEI. */
	@Unique private int calvoscraft$x, calvoscraft$y, calvoscraft$ancho;
	/** Los ingredientes que faltan; null si toca volver a mirarlo. */
	@Unique private Collection<IRecipeSlotView> calvoscraft$faltan;
	@Unique private int calvoscraft$turno;

	@Inject(method = "totalWidth", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$mide(CallbackInfoReturnable<Integer> cir) {
		int w = Recetario.tarjeta(this.recipeLayout.getRectWithBorder().getWidth());
		if (w > 0) {
			cir.setReturnValue(w);
		}
	}

	@Inject(method = "updateBounds", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sitio(int x, int y, CallbackInfo ci) {
		Rect2i con = this.recipeLayout.getRectWithBorder(), sin = this.recipeLayout.getRect();
		int w = Recetario.tarjeta(con.getWidth());
		this.calvoscraft$x = x;
		this.calvoscraft$y = y;
		this.calvoscraft$ancho = w;
		if (w > 0) {
			this.recipeLayout.setPosition(x - con.getX() + sin.getX(), y - con.getY() + sin.getY());
			boolean colocar = this.buttons.getFirst().isVisible();
			for (int i = 0; i < this.buttons.size(); i++) {
				this.buttons.get(i).updateBounds(Recetario.boton(i, x, y, w, con.getHeight(), con.getWidth(), colocar));
			}
			ci.cancel();
		}
	}

	@Inject(method = "draw", at = @At("HEAD"))
	private void calvoscraft$tarjeta(GuiGraphicsExtractor g, int x, int y, float parte, CallbackInfo ci) {
		if (Recetario.activo()) {
			Rect2i r = this.recipeLayout.getRectWithBorder();
			boolean entera = this.calvoscraft$ancho > 0;
			int w = entera ? this.calvoscraft$ancho : r.getWidth(), a = entera ? this.calvoscraft$x : r.getX(), b = entera ? this.calvoscraft$y : r.getY();
			Recetario.tarjeta(g, this.recipeLayout, a, b, w, r.getHeight(), entera, this.buttons.getFirst().isVisible(), x >= a && y >= b && x < a + w && y < b + r.getHeight());
			if (this.calvoscraft$faltan == null) {
				this.calvoscraft$faltan = Recetario.losQueFaltan(this.recipeLayout, this.transferButton.getRecipeTransferError());
			}
			// Lo que falta se ve en rojo siempre, no solo con el ratón encima del botón.
			Recetario.faltan(this.calvoscraft$faltan);
		}
	}

	@Inject(method = "draw", at = @At(value = "INVOKE", target = "Lmezz/jei/gui/recipes/RecipeLayoutWithButtons;isMouseOverNonSlotLayout(II)Z"))
	private void calvoscraft$ya(GuiGraphicsExtractor g, int x, int y, float parte, CallbackInfo ci) {
		Recetario.faltan(List.of());
	}

	@Inject(method = "tick", at = @At("RETURN"))
	private void calvoscraft$repasa(CallbackInfo ci) {
		if (++this.calvoscraft$turno % 4 == 0) {
			this.calvoscraft$faltan = null;
		}
	}

	@WrapOperation(method = "draw", at = @At(value = "INVOKE", target = "Lmezz/jei/gui/elements/IconButton;draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
	private void calvoscraft$boton(IconButton boton, GuiGraphicsExtractor g, int x, int y, float parte, Operation<Void> suyo) {
		if (this.calvoscraft$ancho > 0 && boton == this.buttons.getFirst()) {
			Recetario.colocar(g, boton.getArea(), this.transferButton.getRecipeTransferError(), boton.isMouseOver(x, y));
		} else {
			suyo.call(boton, g, x, y, parte);
		}
	}
}
