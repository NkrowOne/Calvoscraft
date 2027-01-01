package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import gg.calvos.craft.cliente.AdelantoVentanas;
import gg.calvos.craft.cliente.PantallaCarga;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cambia el dibujo de la pantalla de carga, no su funcionamiento: cuándo aparece, cuándo se va y qué espera lo decide Minecraft. */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Unique
	private static final String DIBUJAR = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V";
	@Shadow
	@Final
	private ReloadInstance reload;
	@Unique
	private final PantallaCarga calvoscraft$pantalla = new PantallaCarga();

	@Inject(method = "registerTextures", at = @At("TAIL"))
	private static void calvoscraft$registrar(TextureManager texturas, CallbackInfo info) {
		PantallaCarga.registrar(texturas);
		AdelantoVentanas.imagenes(texturas);
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
	private int calvoscraft$fondo(IntSupplier rojo, Operation<Integer> original) {
		return PantallaCarga.preparada() ? calvoscraft$pantalla.fondo() : original.call(rojo);
	}

	/** Minecraft dibuja su logotipo en dos mitades: la primera se cambia por toda la escena. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = DIBUJAR, ordinal = 0))
	private void calvoscraft$escena(GuiGraphicsExtractor g, RenderPipeline tipo, Identifier imagen, int x, int y, float u, float v, int ancho, int alto, int trozoAncho, int trozoAlto, int imagenAncho, int imagenAlto, int color, Operation<Void> original) {
		if (PantallaCarga.preparada()) {
			calvoscraft$pantalla.dibujar(g, reload.getActualProgress(), ARGB.alpha(color) / 255F);
		} else {
			original.call(g, tipo, imagen, x, y, u, v, ancho, alto, trozoAncho, trozoAlto, imagenAncho, imagenAlto, color);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = DIBUJAR, ordinal = 1))
	private void calvoscraft$nada(GuiGraphicsExtractor g, RenderPipeline tipo, Identifier imagen, int x, int y, float u, float v, int ancho, int alto, int trozoAncho, int trozoAlto, int imagenAncho, int imagenAlto, int color, Operation<Void> original) {
		if (!PantallaCarga.preparada()) {
			original.call(g, tipo, imagen, x, y, u, v, ancho, alto, trozoAncho, trozoAlto, imagenAncho, imagenAlto, color);
		}
	}

	@Inject(method = "extractProgressBar", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$linea(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float alfa, CallbackInfo info) {
		if (PantallaCarga.preparada()) {
			calvoscraft$pantalla.linea(g, alfa);
			info.cancel();
		}
	}
}
