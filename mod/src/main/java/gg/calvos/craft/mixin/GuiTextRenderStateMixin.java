package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los textos de las pantallas que no son nuestras, con nuestra letra y sin sombra. */
@Mixin(GuiTextRenderState.class)
abstract class GuiTextRenderStateMixin {
	@Unique
	private boolean calvoscraft$cambia;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void calvoscraft$preguntar(Font f, FormattedCharSequence texto, Matrix3x2fc sitio, int x, int y, int color, int fondo, boolean sombra, boolean vacios, ScreenRectangle recorte, CallbackInfo ci) {
		this.calvoscraft$cambia = Piel.cambia(f);
	}

	@WrapOperation(method = "ensurePrepared", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"))
	private Font.PreparedText calvoscraft$preparar(Font f, FormattedCharSequence texto, float x, float y, int color, boolean sombra, boolean vacios, int fondo, Operation<Font.PreparedText> original) {
		if (this.calvoscraft$cambia) {
			return original.call(Piel.gruesa(), Piel.vestir(texto), x, y, Piel.legible(color), false, vacios, fondo);
		}
		return original.call(f, texto, x, y, color, sombra && !Piel.es(f), vacios, fondo);
	}
}
