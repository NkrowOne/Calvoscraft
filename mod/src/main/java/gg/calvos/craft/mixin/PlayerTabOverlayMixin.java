package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.ListaJugadores;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La lista de jugadores (tecla Tab) con el diseño de CalvosCraft. */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$lista(GuiGraphicsExtractor g, int ancho, Scoreboard marcador, Objective objetivo, CallbackInfo ci) {
		if (ListaJugadores.dibujar(g)) {
			ci.cancel();
		}
	}
}
