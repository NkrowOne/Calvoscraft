package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import gg.calvos.craft.cliente.ListaJugadores;
import gg.calvos.craft.cliente.Solista;
import net.minecraft.client.MouseHandler;
import net.minecraft.util.Util;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Al pasar de un menú a otro, el puntero se queda donde estaba. Con la lista de jugadores abierta, la rueda del ratón la recorre. Al tocar un instrumento de viento, la rueda y lo que el ratón se mueve hacia arriba o hacia abajo son suyos. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX, accumulatedDY;
	@Shadow
	private double xpos, ypos;
	@Unique
	private double calvoscraft$x, calvoscraft$y;
	@Unique
	private long calvoscraft$cuando = -1;

	@Inject(method = "grabMouse", at = @At(value = "FIELD", target = "Lnet/minecraft/client/MouseHandler;mouseGrabbed:Z", opcode = Opcodes.PUTFIELD))
	private void calvoscraft$recuerda(CallbackInfo ci) {
		this.calvoscraft$x = this.xpos;
		this.calvoscraft$y = this.ypos;
		this.calvoscraft$cuando = Util.getMillis();
	}

	/** Entre dos menús del servidor se ve el juego un instante, y Minecraft llevaba el puntero al centro. */
	@WrapOperation(method = "releaseMouse", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/InputConstants;releaseMouse(Lcom/mojang/blaze3d/platform/Window;DD)V"))
	private void calvoscraft$sigue(Window ventana, double x, double y, Operation<Void> original) {
		if (this.calvoscraft$cuando >= 0 && Util.getMillis() - this.calvoscraft$cuando < 300) {
			this.xpos = x = this.calvoscraft$x;
			this.ypos = y = this.calvoscraft$y;
		}
		original.call(ventana, x, y);
	}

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
