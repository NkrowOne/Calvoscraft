package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Contenedores;
import gg.calvos.craft.cliente.MenusPropios;
import gg.calvos.craft.cliente.Recipiente;
import gg.calvos.craft.cliente.VentanaPropia;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los menús que son un cofre dibujado llevan detrás lo mismo que las ventanas: el juego desenfocado, y no el degradado negro de Minecraft. Con el inventario, los cofres, las ventanas de los mods y las recetas de JEI, el juego se ve nítido, bajo un velo más claro que el de Minecraft. */
@Mixin(Screen.class)
abstract class ScreenMixin {
	@Shadow
	public int width;
	@Shadow
	public int height;

	@Shadow
	protected abstract void extractBlurredBackground(GuiGraphicsExtractor g);

	@Inject(method = "extractTransparentBackground", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$fondo(GuiGraphicsExtractor g, CallbackInfo ci) {
		Screen yo = (Screen) (Object) this;
		if (Contenedores.nitido(yo)) {
			g.fill(0, 0, this.width, this.height, Contenedores.VELO);
			Recipiente.pintar(g, yo);
			ci.cancel();
		} else if (MenusPropios.es(yo)) {
			this.extractBlurredBackground(g);
			g.fill(0, 0, this.width, this.height, VentanaPropia.VELO);
			ci.cancel();
		}
	}
}
