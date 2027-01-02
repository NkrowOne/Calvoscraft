package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.RuedaGestos;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.WidgetSprites;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las flechas que pasan de página en Emotecraft: usaba las grises del libro de recetas. */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.screen.utils.PageButton", remap = false)
abstract class PaginaGestosMixin {
	@Shadow
	@Final
	protected WidgetSprites sprites;

	@Inject(method = "extractContents(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$flecha(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (RuedaGestos.flecha(g, (AbstractWidget) (Object) this, this.sprites.enabled().getPath().contains("forward"))) {
			ci.cancel();
		}
	}
}
