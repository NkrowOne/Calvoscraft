package gg.calvos.craft.mixin;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** LambDynamicLights calcula en cada tic si cada figura alumbra, y en la ciudad hay cientos que no. A esas basta con mirarlas al aparecer y una vez por segundo. Las que alumbran siguen como siempre. */
@Pseudo
@Mixin(targets = "dev.lambdaurora.lambdynlights.LambDynLights", remap = false)
abstract class LucesDinamicasMixin {
	/** Cuánto alumbra una cosa ahora; nulo si esta versión no lo dice igual. */
	@Unique
	private static final MethodHandle CALVOSCRAFT$LUZ = calvoscraft$luz();

	@Unique
	private static MethodHandle calvoscraft$luz() {
		try {
			Class<?> cosa = Class.forName("dev.lambdaurora.lambdynlights.engine.source.EntityDynamicLightSource");
			return MethodHandles.publicLookup().findVirtual(cosa, "getLuminance", MethodType.methodType(int.class)).asType(MethodType.methodType(int.class, Object.class));
		} catch (ReflectiveOperationException | LinkageError e) {
			return null;
		}
	}

	@Inject(method = "shouldTick(Ldev/lambdaurora/lambdynlights/engine/source/EntityDynamicLightSource;)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$noAlumbra(@Coerce Object cosa, CallbackInfoReturnable<Boolean> cir) throws Throwable {
		if (CALVOSCRAFT$LUZ != null && cosa instanceof Display d && d.tickCount > 2 && (d.tickCount + d.getId()) % 20 != 0 && !d.isRemoved() && (int) CALVOSCRAFT$LUZ.invokeExact(cosa) == 0) {
			cir.setReturnValue(false);
		}
	}
}
