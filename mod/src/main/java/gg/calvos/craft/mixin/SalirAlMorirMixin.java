package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Marco;
import gg.calvos.craft.cliente.MuertePropia;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La pregunta de antes de salir al menú principal desde la pantalla de muerte: el mismo velo y el marco de las demás. */
@Mixin(DeathScreen.TitleConfirmScreen.class)
abstract class SalirAlMorirMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fondo(GuiGraphicsExtractor g, int raton, int altura, float a, CallbackInfo ci) {
		MuertePropia.velo(g, 1);
		Marco.dibujar((Screen) (Object) this, g);
		ci.cancel();
	}
}
