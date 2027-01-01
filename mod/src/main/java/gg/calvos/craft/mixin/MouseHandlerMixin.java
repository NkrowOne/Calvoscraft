package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.ListaJugadores;
import gg.calvos.craft.cliente.Solista;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Con la lista de jugadores abierta, la rueda del ratón la recorre. Al tocar un instrumento de viento, la rueda y lo que el ratón se mueve hacia arriba o hacia abajo son suyos. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX, accumulatedDY;

	@Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
	private void calvoscraft$toca(CallbackInfo ci) {
		Solista.Raton suyo = Solista.mueve(this.accumulatedDX, this.accumulatedDY);
		this.accumulatedDX = suyo == Solista.Raton.TODO ? 0 : this.accumulatedDX;
		this.accumulatedDY = suyo == Solista.Raton.LIBRE ? this.accumulatedDY : 0;
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$lista(long ventana, double x, double y, CallbackInfo ci) {
		if (ListaJugadores.rueda(y) || Solista.rueda(y)) {
			ci.cancel();
		}
	}
}
