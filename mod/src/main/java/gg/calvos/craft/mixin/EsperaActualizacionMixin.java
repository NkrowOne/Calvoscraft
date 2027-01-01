package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.EsperaPropia;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La pantalla de conexión perdida, cuando lo que pasa es que llega una actualización (cliente/EsperaPropia.java). Las demás, en DisconnectedScreenMixin. */
@Mixin(DisconnectedScreen.class)
abstract class EsperaActualizacionMixin extends Screen {
	@Shadow
	@Final
	private DisconnectionDetails details;
	@Unique
	private EsperaPropia calvoscraft$espera;

	private EsperaActualizacionMixin(Component titulo) {
		super(titulo);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void calvoscraft$esperar(CallbackInfo ci) {
		if (this.calvoscraft$espera == null && EsperaPropia.es(this.details.reason())) {
			this.calvoscraft$espera = new EsperaPropia();
		}
		if (this.calvoscraft$espera != null) {
			this.clearWidgets();
			this.calvoscraft$espera.botones().forEach(this::addRenderableWidget);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		if (this.calvoscraft$espera != null) {
			this.calvoscraft$espera.dibujar(g, raton, altura, a);
		} else {
			super.extractRenderState(g, raton, altura, a);
		}
	}

	/** Sin el marco que Piel y Marco ponen alrededor de los botones de Minecraft: esta ventana ya trae el suyo. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g, int raton, int altura, float a) {
		if (this.calvoscraft$espera != null) {
			this.extractPanorama(g, a);
			this.extractBlurredBackground(g);
			this.extractMenuBackground(g);
		} else {
			super.extractBackground(g, raton, altura, a);
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (this.calvoscraft$espera != null) {
			this.calvoscraft$espera.tic();
		}
	}

	@Override
	public void removed() {
		super.removed();
		if (this.calvoscraft$espera != null) {
			this.calvoscraft$espera.cerrar();
		}
	}
}
