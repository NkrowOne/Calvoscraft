package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Sociales;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.social.PlayerEntry;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cada jugador de las interacciones sociales (cliente/Sociales.java). */
@Mixin(PlayerEntry.class)
abstract class PlayerEntryMixin {
	@Shadow
	private boolean isRemoved;
	@Shadow
	private boolean hasDraftReport;
	@Shadow
	private Button hideButton;
	@Shadow
	private Button showButton;
	@Shadow
	private Button reportButton;

	@Inject(method = "extractContent", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fila(GuiGraphicsExtractor g, int raton, int altura, boolean encima, float a, CallbackInfo ci) {
		if (!Sociales.hay()) {
			return;
		}
		Sociales.fila(g, (PlayerEntry) (Object) this, this.hideButton, this.showButton, this.reportButton, this.isRemoved, raton, altura, a);
		if (this.hasDraftReport && this.reportButton != null) {
			g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("icon/draft_report"), this.reportButton.getX() + 9, this.reportButton.getY() - 3, 15, 15);
		}
		ci.cancel();
	}
}
