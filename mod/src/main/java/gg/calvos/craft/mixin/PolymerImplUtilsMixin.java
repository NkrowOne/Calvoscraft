package gg.calvos.craft.mixin;

import eu.pb4.polymer.core.impl.PolymerImplUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Polymer comprueba en cada tick qué bloque mira cada jugador. Si mira hacia terreno sin generar, el servidor entero
 * se detenía hasta tenerlo: varios segundos de parón al explorar o al salir de un portal. Ahí todavía no hay nada que picar.
 */
@Mixin(value = PolymerImplUtils.class, remap = false)
abstract class PolymerImplUtilsMixin {
	@Inject(method = "clientCorrectedBlockClip", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$sinEsperar(ServerPlayer j, boolean liquidos, CallbackInfoReturnable<BlockHitResult> r) {
		ServerChunkCache trozos = j.level().getChunkSource();
		Vec3 ojos = j.getEyePosition();
		double alcance = j.blockInteractionRange() + 1;
		for (int x = (int) Math.floor(ojos.x - alcance) >> 4; x <= (int) Math.floor(ojos.x + alcance) >> 4; x++) {
			for (int z = (int) Math.floor(ojos.z - alcance) >> 4; z <= (int) Math.floor(ojos.z + alcance) >> 4; z++) {
				if (trozos.getChunkNow(x, z) == null) {
					r.setReturnValue(BlockHitResult.miss(ojos, Direction.UP, BlockPos.containing(ojos)));
					return;
				}
			}
		}
	}
}
