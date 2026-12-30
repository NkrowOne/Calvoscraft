package rodaje.mixin;

import com.mojang.blaze3d.platform.Window;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.cliente.Director;

/** El tamaño de lo que se graba, interfaz incluida, no depende de la ventana ni del monitor. */
@Mixin(Window.class)
abstract class VentanaMixin {
	@Shadow
	private int framebufferWidth;
	@Shadow
	private int framebufferHeight;

	@Inject(method = "getWidth", at = @At("HEAD"), cancellable = true)
	private void rodaje$ancho(CallbackInfoReturnable<Integer> cir) {
		if (Director.ancho > 0) {
			cir.setReturnValue(Director.ancho);
		}
	}

	@Inject(method = "getHeight", at = @At("HEAD"), cancellable = true)
	private void rodaje$alto(CallbackInfoReturnable<Integer> cir) {
		if (Director.alto > 0) {
			cir.setReturnValue(Director.alto);
		}
	}

	@Redirect(method = {"calculateScale", "setGuiScale"}, at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/platform/Window;framebufferWidth:I", opcode = Opcodes.GETFIELD))
	private int rodaje$anchoInterfaz(Window v) {
		return Director.ancho > 0 ? Director.ancho : framebufferWidth;
	}

	@Redirect(method = {"calculateScale", "setGuiScale"}, at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/platform/Window;framebufferHeight:I", opcode = Opcodes.GETFIELD))
	private int rodaje$altoInterfaz(Window v) {
		return Director.alto > 0 ? Director.alto : framebufferHeight;
	}
}
