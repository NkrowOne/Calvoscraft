package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.Marco;
import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dice cuándo se prepara y se dibuja una pantalla que lleva nuestra letra (Piel), y quita la nuestra que no se pueda dibujar. */
@Mixin(Screen.class)
abstract class PantallaConPielMixin {
	@WrapMethod(method = "extractRenderStateWithTooltipAndSubtitles")
	private void calvoscraft$dibujar(GuiGraphicsExtractor g, int raton, int altura, float a, Operation<Void> original) {
		Screen yo = (Screen) (Object) this;
		boolean si = Piel.entra(yo);
		try {
			original.call(g, raton, altura, a);
		} catch (RuntimeException | LinkageError e) {
			// Un fallo al dibujar una ventana nuestra quita la ventana: no cierra el juego.
			if (!yo.getClass().getName().startsWith("gg.calvos.craft.")) {
				throw e;
			}
			CalvosCraft.LOG.error("No se ha podido dibujar la ventana «{}»", yo.getTitle().getString(), e);
			Minecraft.getInstance().execute(() -> {
				if (Minecraft.getInstance().gui.screen() == yo) {
					yo.onClose();
				}
			});
		} finally {
			Piel.sale(si);
		}
	}

	@WrapMethod(method = "init(II)V")
	private void calvoscraft$preparar(int ancho, int alto, Operation<Void> original) {
		boolean si = Piel.entra((Screen) (Object) this);
		try {
			original.call(ancho, alto);
		} finally {
			Piel.sale(si);
		}
	}

	@WrapMethod(method = "resize")
	private void calvoscraft$cambiarDeTamano(int ancho, int alto, Operation<Void> original) {
		boolean si = Piel.entra((Screen) (Object) this);
		try {
			original.call(ancho, alto);
		} finally {
			Piel.sale(si);
		}
	}

	@WrapMethod(method = "rebuildWidgets")
	private void calvoscraft$rehacer(Operation<Void> original) {
		boolean si = Piel.entra((Screen) (Object) this);
		try {
			original.call();
		} finally {
			Piel.sale(si);
		}
	}

	@Inject(method = "extractBackground", at = @At("TAIL"))
	private void calvoscraft$marco(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		Marco.dibujar((Screen) (Object) this, g);
	}
}
