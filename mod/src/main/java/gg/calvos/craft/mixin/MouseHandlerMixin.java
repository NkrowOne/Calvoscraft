package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.ListaJugadores;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Con la lista de jugadores abierta, la rueda del ratón la recorre. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$lista(long ventana, double x, double y, CallbackInfo ci) {
		if (ListaJugadores.rueda(y)) {
			ci.cancel();
		}
	}
}
