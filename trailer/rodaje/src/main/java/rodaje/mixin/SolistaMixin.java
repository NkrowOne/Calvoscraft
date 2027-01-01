package rodaje.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rodaje.Reloj;

/** El arco, los palillos y el vaivén de quien toca también siguen nuestro reloj. Desde la 2.1. */
@Pseudo
@Mixin(targets = "gg.calvos.craft.cliente.Solista", remap = false)
abstract class SolistaMixin {
	@Inject(method = "ahora", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
	private static void rodaje$ahora(CallbackInfoReturnable<Long> cir) {
		cir.setReturnValue(Reloj.nanos() / 1_000_000);
	}
}
