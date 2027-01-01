package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.Recetario;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.PageNavigation;
import mezz.jei.gui.elements.IconButton;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** La página de la lista de objetos, con nuestra letra. */
@Pseudo
@Mixin(value = PageNavigation.class, remap = false)
abstract class PageNavigationMixin {
	@Shadow @Final private IconButton nextButton;
	@Shadow @Final private IconButton backButton;
	@Shadow private String pageNumDisplayString;

	/** Con una lista estrecha, las flechas se estrechan para que el número de la página se lea siempre. */
	@ModifyVariable(method = "updateBounds", at = @At("STORE"), ordinal = 0)
	private int calvoscraft$estrechas(int lado, @Local(argsOnly = true) ImmutableRect2i barra) {
		return Recetario.activo() ? Recetario.flecha(lado, barra.width()) : lado;
	}

	@WrapOperation(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
	private void calvoscraft$barra(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> suyo) {
		if (Recetario.activo()) {
			Recetario.pagina(g, this.pageNumDisplayString, this.backButton.getArea(), this.nextButton.getArea());
		} else {
			suyo.call(g, x0, y0, x1, y1, color);
		}
	}

	@WrapOperation(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
	private void calvoscraft$numero(GuiGraphicsExtractor g, Font letra, String pagina, int x, int y, int color, Operation<Void> suyo) {
		if (!Recetario.activo()) {
			suyo.call(g, letra, pagina, x, y, color);
		}
	}
}
