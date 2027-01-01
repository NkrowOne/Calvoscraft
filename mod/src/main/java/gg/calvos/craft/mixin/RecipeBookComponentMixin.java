package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import gg.calvos.craft.cliente.Libro;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.recipebook.GhostSlots;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.RecipeBookTabButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El libro de recetas, con nuestro marco y sin pestañas por fuera. */
@Mixin(RecipeBookComponent.class)
abstract class RecipeBookComponentMixin implements Libro.Interior {
	@Shadow
	private int xOffset;
	@Shadow
	private int width;
	@Shadow
	private int height;
	@Shadow
	@Final
	private GhostSlots ghostSlots;
	@Shadow
	@Final
	private List<RecipeBookTabButton> tabButtons;
	@Shadow
	@Final
	private RecipeBookPage recipeBookPage;
	@Shadow
	private RecipeBookTabButton selectedTab;
	@Shadow
	protected CycleButton<Boolean> filterButton;
	@Shadow
	private EditBox searchBox;
	@Shadow
	private ScreenRectangle magnifierIconPlacement;

	@Override
	public boolean calvoscraft$solo() {
		return this.xOffset == 0;
	}

	@Override
	public boolean calvoscraft$marcada() {
		return ((Libro.Marcas) this.ghostSlots).calvoscraft$hay();
	}

	@Override
	public Libro.Paginas calvoscraft$paginas() {
		return (Libro.Paginas) this.recipeBookPage;
	}

	@Unique
	private int[] calvoscraft$marco() {
		return Libro.marco(this.width, this.height, this.calvoscraft$solo());
	}

	@Inject(method = "getXOrigin", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$izquierda(CallbackInfoReturnable<Integer> ci) {
		int[] m = this.calvoscraft$marco();
		if (m != null) {
			ci.setReturnValue(Libro.columna(m));
		}
	}

	@Inject(method = "getYOrigin", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$arriba(CallbackInfoReturnable<Integer> ci) {
		int[] m = this.calvoscraft$marco();
		if (m != null) {
			ci.setReturnValue(Libro.rejilla(m));
		}
	}

	/** La ventana se queda donde está: el libro se abre a su izquierda. */
	@Inject(method = "updateScreenPosition", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sitio(int ancho, int suya, CallbackInfoReturnable<Integer> ci) {
		if (this.calvoscraft$marco() != null && ((RecipeBookComponent<?>) (Object) this).isVisible() && !this.calvoscraft$solo()) {
			ci.setReturnValue(Libro.ventana(ancho, suya));
		}
	}

	@Inject(method = "initVisuals", at = @At("TAIL"))
	private void calvoscraft$repartir(CallbackInfo ci) {
		int[] m = this.calvoscraft$marco();
		if (m != null) {
			Libro.repartir(m, this.searchBox, this.filterButton, this.calvoscraft$paginas().calvoscraft$antes(), this.calvoscraft$paginas().calvoscraft$despues());
			this.magnifierIconPlacement = Libro.lupa(m);
		}
	}

	@Inject(method = "updateTabs", at = @At("TAIL"))
	private void calvoscraft$clases(boolean filtra, CallbackInfo ci) {
		int[] m = this.calvoscraft$marco();
		if (m != null) {
			int n = 0;
			for (RecipeBookTabButton b : this.tabButtons) {
				if (b.visible) {
					Libro.clase(m, b, n++, b.getCategory());
				}
			}
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private void calvoscraft$fondo(GuiGraphicsExtractor g, RenderPipeline modo, Identifier cual, int x, int y, float u, float v, int w, int h, int ancho, int alto, Operation<Void> suyo) {
		int[] m = this.calvoscraft$marco();
		if (m == null) {
			suyo.call(g, modo, cual, x, y, u, v, w, h, ancho, alto);
		} else {
			Libro.Paginas q = this.calvoscraft$paginas();
			Libro.pintar(g, m, this.selectedTab.getCategory(), this.searchBox.getValue(), this.filterButton.getValue(), q.calvoscraft$cuantas(), q.calvoscraft$pagina(), q.calvoscraft$total(), q.calvoscraft$variantes());
		}
	}
}
