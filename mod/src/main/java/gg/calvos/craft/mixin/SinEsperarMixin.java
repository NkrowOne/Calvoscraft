package gg.calvos.craft.mixin;

import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Quien pregunta por una zona «solo si está cargada» no debe esperar a que se termine de crear, y el juego espera si ya
 * está en ello: al mirar los choques junto al borde, varios segundos para todos. Lo que se corrige es el método con el que
 * Lithium sustituye al del juego; por eso va después (prioridad) y, si cambia de nombre, el servidor no arranca.
 */
@Mixin(value = ServerChunkCache.class, priority = 1500)
abstract class SinEsperarMixin {
	@Shadow
	public abstract LevelChunk getChunkNow(int x, int z);

	@Inject(method = "getChunkBlocking", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$siEsta(int x, int z, ChunkStatus estado, boolean cargar, CallbackInfoReturnable<ChunkAccess> cir) {
		if (!cargar && estado == ChunkStatus.FULL) {
			cir.setReturnValue(this.getChunkNow(x, z));
		}
	}
}
