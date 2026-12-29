package rodaje.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import rodaje.Reloj;

/** Las sombras, el agua y las hojas de los shaders también siguen nuestro reloj. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.SystemTimeUniforms$Timer", remap = false)
abstract class IrisRelojMixin {
	@ModifyVariable(method = "beginFrame", at = @At("HEAD"), argsOnly = true, require = 0)
	private long rodaje$hora(long ns) {
		return Reloj.nanos();
	}
}
