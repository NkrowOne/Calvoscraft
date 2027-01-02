package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.RuedaGestos;
import io.github.kosmx.emotes.arch.screen.widget.IChooseElement;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las casillas de la rueda de gestos, con nuestras tarjetas: eran cuadrados grises. */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.screen.widget.preview.elemets.PlayerChooseElement", remap = false)
abstract class RuedaGestosMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$tarjeta(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (RuedaGestos.esNuestra(this)) {
			RuedaGestos.tarjeta(g, (AbstractWidget) (Object) this, ((IChooseElement) this).hasEmote());
			ci.cancel();
		}
	}

	@Inject(method = "extractHover", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinVelo(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (RuedaGestos.esNuestra(this)) {
			ci.cancel();
		}
	}

	/** El número va dentro de la tarjeta: lo pone {@link RuedaGestos}. */
	@Inject(method = "extractTileId", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinNumero(GuiGraphicsExtractor g, float abierta, CallbackInfo ci) {
		if (RuedaGestos.esNuestra(this)) {
			ci.cancel();
		}
	}
}
