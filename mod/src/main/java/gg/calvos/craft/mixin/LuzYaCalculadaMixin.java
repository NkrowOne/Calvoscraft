package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Al cargar un trozo que ya tiene la luz calculada, el juego anota que no la tiene y, acto seguido, que sí: no cambia nada,
 * pero lo da por cambiado y lo vuelve a guardar. Si la luz ya está, no se anota nada. Va con {@link ZonaLeidaMixin}.
 */
@Mixin(ThreadedLevelLightEngine.class)
abstract class LuzYaCalculadaMixin {
	@WrapOperation(method = "lightChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;setLightCorrect(Z)V"))
	private void calvoscraft$siFalta(ChunkAccess trozo, boolean bien, Operation<Void> anotar, @Local(argsOnly = true) boolean calculada) {
		if (!calculada) {
			anotar.call(trozo, bien);
		}
	}

	@WrapOperation(method = "lambda$lightChunk$2", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;setLightCorrect(Z)V"))
	private static void calvoscraft$siFaltaba(ChunkAccess trozo, boolean bien, Operation<Void> anotar) {
		if (!trozo.isLightCorrect()) {
			anotar.call(trozo, bien);
		}
	}
}
