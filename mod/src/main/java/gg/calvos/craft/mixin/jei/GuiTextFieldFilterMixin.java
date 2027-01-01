package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.CajaDelChat;
import gg.calvos.craft.cliente.Recetario;
import java.util.function.BooleanSupplier;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.input.GuiTextFieldFilter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El buscador de objetos, con su lupa y una frase que dice para qué es: antes era un recuadro vacío. */
@Pseudo
@Mixin(value = GuiTextFieldFilter.class, remap = false)
abstract class GuiTextFieldFilterMixin extends EditBox {
	@Shadow @Final private BooleanSupplier filterEmpty;
	@Shadow private ImmutableRect2i backgroundBounds;

	private GuiTextFieldFilterMixin(Font letra, int x, int y, int w, int h, Component texto) {
		super(letra, x, y, w, h, texto);
	}

	@Inject(method = "updateBounds", at = @At("TAIL"))
	private void calvoscraft$sitio(ImmutableRect2i donde, CallbackInfo ci) {
		if (Recetario.activo()) {
			CajaDelChat.letra(this);
			this.setX(this.getX() + Recetario.LUPA);
			this.width = Math.max(0, this.width - Recetario.LUPA);
		}
	}

	@Inject(method = "extractBackgroundRenderState", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fondo(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (this.isVisible() && Recetario.activo() && Recetario.buscador(g, this.backgroundBounds, this.isFocused(), this.getValue().isEmpty(), !this.getValue().isEmpty() && this.filterEmpty.getAsBoolean())) {
			ci.cancel();
		}
	}
}
