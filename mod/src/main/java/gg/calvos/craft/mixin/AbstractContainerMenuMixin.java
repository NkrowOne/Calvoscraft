package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.ObjetoBase;
import gg.calvos.craft.juego.Personales;
import gg.calvos.craft.juego.Propio;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El Centinela y las torretas se quedan en el inventario de su dueño, y lo que es solo suyo, ahí o en su baúl. Un arma o una mochila personal no la saca de un cofre otro jugador. */
@Mixin(AbstractContainerMenu.class)
abstract class AbstractContainerMenuMixin {
	@Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$seQueda(int hueco, int boton, ContainerInput tipo, Player quien, CallbackInfo ci) {
		if (ObjetoBase.impide((AbstractContainerMenu) (Object) this, hueco, boton, tipo, quien) || Propio.impide((AbstractContainerMenu) (Object) this, hueco, boton, tipo, quien)
			|| Personales.impide((AbstractContainerMenu) (Object) this, hueco, quien)) {
			ci.cancel();
		}
	}
}
