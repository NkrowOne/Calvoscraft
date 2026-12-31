package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.Terreno;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Quien pregunta por una zona «solo si está cargada» no debe esperar a que se termine de crear, y el juego espera si ya
 * está en ello: al mirar los choques junto al borde, varios segundos para todos. Tampoco esperan las criaturas ni los bloques
 * que trabajan ({@link Terreno#sinCrear}). Lo que se corrige es el método con el que Lithium sustituye al del juego; por eso
 * va después (prioridad) y, si cambia de nombre, el servidor no arranca.
 */
@Mixin(value = ServerChunkCache.class, priority = 1500)
abstract class SinEsperarMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Shadow
	public abstract LevelChunk getChunkNow(int x, int z);

	@WrapMethod(method = "getChunkBlocking")
	private ChunkAccess calvoscraft$siEsta(int x, int z, ChunkStatus estado, boolean cargar, Operation<ChunkAccess> esperar) {
		boolean entero = estado == ChunkStatus.FULL;
		if (!cargar && entero) {
			return this.getChunkNow(x, z);
		}
		if (!Terreno.sinCrear) {
			return esperar.call(x, z, estado, cargar);
		}
		if (entero && this.getChunkNow(x, z) == null && Terreno.nuevo(this.level, x, z)) {
			return Terreno.vacio(this.level, x, z);
		}
		// Mientras espera a que se cargue uno guardado, el juego atiende otras cosas, y a esas no les vale un trozo vacío.
		Terreno.sinCrear = false;
		try {
			return esperar.call(x, z, estado, cargar);
		} finally {
			Terreno.sinCrear = true;
		}
	}

	/** Lithium recuerda los últimos trozos que ha dado: uno vacío solo le vale a quien lo ha pedido. */
	@Inject(method = "addToCache", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$vacioNo(long clave, ChunkAccess zona, CallbackInfo ci) {
		if (zona instanceof EmptyLevelChunk) {
			ci.cancel();
		}
	}
}
