package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recetario;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.buttons.IIconButtonController;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.common.gui.elements.ScalableDrawable;
import mezz.jei.common.input.IInputTarget;
import mezz.jei.common.input.handlers.InputGroup;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.elements.IconButton;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import mezz.jei.gui.recipes.RecipeCategoryTitle;
import mezz.jei.gui.recipes.RecipeGuiLayouts;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La ventana de recetas de JEI, con una sola cabecera, el alto de lo que lleva y un botón para volver ({@link Recetario}). */
@Pseudo
@Mixin(value = RecipesGui.class, remap = false)
abstract class RecipesGuiMixin extends Screen {
	@Shadow @Final private IRecipeGuiLogic logic;
	@Shadow @Final private RecipeGuiLayouts layouts;
	@Shadow @Final private IconButton nextRecipeCategory;
	@Shadow @Final private IconButton previousRecipeCategory;
	@Shadow @Final private IconButton nextPage;
	@Shadow @Final private IconButton previousPage;
	@Shadow @Final @Mutable private IInputTarget inputHandler;
	@Shadow private ImmutableRect2i idealArea;
	@Shadow private ImmutableRect2i area;
	@Shadow private RecipeCategoryTitle recipeCategoryTitle;
	@Shadow private String pageString;
	@Unique private IconButton calvoscraft$volver;

	private RecipesGuiMixin(Component titulo) {
		super(titulo);
	}

	@Shadow
	private int getScrollbarSpace() {
		return 0;
	}

	@Shadow
	private ImmutableRect2i getRecipeLayoutsArea(ImmutableRect2i area) {
		return area;
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void calvoscraft$crear(CallbackInfo ci) {
		this.calvoscraft$volver = new IconButton(new IIconButtonController() {
			@Override
			public boolean onPress(IJeiUserInput pulsacion) {
				// A lo que se miraba antes y, si es lo primero, a la ventana desde la que se entró.
				if (!pulsacion.isSimulate() && !RecipesGuiMixin.this.logic.back()) {
					RecipesGuiMixin.this.onClose();
				}
				return true;
			}

			@Override
			public void getTooltips(ITooltipBuilder texto) {
				texto.add(Component.literal("Volver"));
			}
		});
		this.inputHandler = new InputGroup("Calvoscraft", this.calvoscraft$volver.createInputHandler(), this.inputHandler);
	}

	// ---- El reparto ----

	@Inject(method = "updateSize", at = @At(value = "INVOKE", target = "Lmezz/jei/gui/recipes/RecipesGui;updateNavigation()V"))
	private void calvoscraft$sitio(CallbackInfo ci) {
		if (Recetario.activo()) {
			this.area = this.idealArea = Recetario.sitio(this.idealArea, this.width, this.height);
		}
	}

	@Inject(method = "getRecipeLayoutsArea", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dentro(ImmutableRect2i area, CallbackInfoReturnable<ImmutableRect2i> cir) {
		if (Recetario.activo()) {
			cir.setReturnValue(Recetario.dentro(area, this.getScrollbarSpace()));
		}
	}

	@Inject(method = "updateLayout", at = @At("HEAD"))
	private void calvoscraft$empezar(CallbackInfo ci) {
		Recetario.empezar(this.logic.getSelectedRecipeCategory(), this.getRecipeLayoutsArea(this.idealArea));
	}

	@WrapOperation(method = "updateLayout", at = @At(value = "INVOKE", target = "Lmezz/jei/gui/recipes/RecipesGui;calculateAreaToFitLayouts(Lmezz/jei/common/util/ImmutableRect2i;II)Lmezz/jei/common/util/ImmutableRect2i;"))
	private ImmutableRect2i calvoscraft$medir(ImmutableRect2i ideal, int pantalla, int ancho, Operation<ImmutableRect2i> suyo) {
		var recetas = this.layouts.getVisibleRecipeLayouts();
		if (!Recetario.activo() || recetas.isEmpty()) {
			return suyo.call(ideal, pantalla, ancho);
		}
		int n = recetas.size(), columnas = Math.max(1, this.logic.getRecipeGuiGrid().columns());
		boolean seguido = this.logic.isScrolling();
		ImmutableRect2i nuestra = Recetario.medir(ideal, pantalla, ancho, recetas.getFirst().getRectWithBorder().getHeight(), this.logic.hasMultiplePages() ? Math.max(2, n) : n,
			this.logic.hasMultiplePages() ? this.logic.getRecipeGuiGrid().rows() : (n + columnas - 1) / columnas, (int) this.logic.getCraftingStations().count());
		return seguido ? new ImmutableRect2i(nuestra.x(), nuestra.y(), nuestra.width(), ideal.height()) : nuestra;
	}

	@Inject(method = "updateLayout", at = @At("TAIL"))
	private void calvoscraft$botones(CallbackInfo ci) {
		if (!Recetario.activo() || this.idealArea.isEmpty()) {
			return;
		}
		boolean paginas = this.calvoscraft$paginas();
		// De una clase a otra se pasa con las pestañas.
		this.nextRecipeCategory.updateBounds(ImmutableRect2i.EMPTY);
		this.previousRecipeCategory.updateBounds(ImmutableRect2i.EMPTY);
		this.calvoscraft$volver.updateBounds(Recetario.boton(0));
		this.nextPage.updateBounds(paginas ? Recetario.boton(1) : ImmutableRect2i.EMPTY);
		this.previousPage.updateBounds(paginas ? Recetario.boton(2) : ImmutableRect2i.EMPTY);
		this.recipeCategoryTitle = new RecipeCategoryTitle(FormattedCharSequence.EMPTY, null, Recetario.titulo(paginas));
	}

	@Unique
	private boolean calvoscraft$paginas() {
		return !this.logic.isScrolling() && this.logic.hasMultiplePages();
	}

	// ---- El dibujo ----

	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lmezz/jei/common/gui/elements/ScalableDrawable;draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lmezz/jei/common/util/ImmutableRect2i;)V"))
	private void calvoscraft$marco(ScalableDrawable fondo, GuiGraphicsExtractor g, ImmutableRect2i area, Operation<Void> suyo) {
		if (Recetario.activo()) {
			Recetario.pintar(g, this.logic.getSelectedRecipeCategory(), this.logic.getFocuses(), this.calvoscraft$paginas() ? this.pageString : null);
		} else {
			suyo.call(fondo, g, area);
		}
	}

	@WrapMethod(method = "extractRenderState")
	private void calvoscraft$pintar(GuiGraphicsExtractor g, int x, int y, float parte, Operation<Void> suyo) {
		Recetario.dentro(true);
		try {
			suyo.call(g, x, y, parte);
		} finally {
			Recetario.dentro(false);
		}
	}

	/** Las dos barras de JEI, la del nombre y la de la página: el nombre ya va en la cabecera. */
	@WrapOperation(method = "extractRenderState", at = {
		@At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0),
		@At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 1)
	})
	private void calvoscraft$sinBarras(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> suyo) {
		if (!Recetario.activo()) {
			suyo.call(g, x0, y0, x1, y1, color);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lmezz/jei/common/util/StringUtil;drawCenteredStringWithShadow(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;Ljava/lang/String;Lmezz/jei/common/util/ImmutableRect2i;I)V"))
	private void calvoscraft$sinPagina(GuiGraphicsExtractor g, Font letra, String pagina, ImmutableRect2i donde, int color, Operation<Void> suyo) {
		if (!Recetario.activo()) {
			suyo.call(g, letra, pagina, donde, color);
		}
	}

	@Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lmezz/jei/gui/elements/ScrollbarWidget;draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
	private void calvoscraft$volver(GuiGraphicsExtractor g, int x, int y, float parte, CallbackInfo ci) {
		if (Recetario.activo()) {
			Recetario.botonVolver(g, this.calvoscraft$volver.isMouseOver(x, y));
		}
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void calvoscraft$consejo(GuiGraphicsExtractor g, int x, int y, float parte, CallbackInfo ci) {
		if (Recetario.activo()) {
			this.calvoscraft$volver.drawTooltips(g, x, y);
		}
	}
}
