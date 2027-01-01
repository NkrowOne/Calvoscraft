package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.InicioPropio;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El menú principal, con nuestro diseño (cliente/InicioPropio.java). */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
	@Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/TitleScreen;extractPanorama(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V", shift = At.Shift.AFTER))
	private void calvoscraft$fondo(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		if (!Minecraft.getInstance().isDemo()) {
			InicioPropio.fondo(g);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V"))
	private void calvoscraft$logotipo(LogoRenderer suyo, GuiGraphicsExtractor g, int ancho, float alfa, Operation<Void> original) {
		if (Minecraft.getInstance().isDemo()) {
			original.call(suyo, g, ancho, alfa);
		} else {
			InicioPropio.logotipo(g, alfa);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
	private void calvoscraft$version(GuiGraphicsExtractor g, Font letra, String t, int x, int y, int color, Operation<Void> original) {
		if (Minecraft.getInstance().isDemo()) {
			original.call(g, letra, t, x, y, color);
		} else {
			InicioPropio.version(g, t, ARGB.alpha(color) / 255F);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/SplashRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/client/gui/Font;F)V"))
	private void calvoscraft$frase(SplashRenderer suya, GuiGraphicsExtractor g, int ancho, Font letra, float alfa, Operation<Void> original) {
		if (Minecraft.getInstance().isDemo() || !InicioPropio.frase(g, ((SplashRendererAccessor) suya).calvoscraft$frase().getString(), alfa)) {
			original.call(suya, g, ancho, letra, alfa);
		}
	}
}
