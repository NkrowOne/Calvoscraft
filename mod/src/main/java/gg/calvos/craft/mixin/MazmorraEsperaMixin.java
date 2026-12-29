package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Mazmorras;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * El mod daba por cargada una zona en cuanto alguien la pedía, aunque aún se estuviera generando: al construir en ella,
 * el servidor entero se detenía varios segundos. Se espera a que estén listas esa zona y las que la rodean.
 */
@Pseudo
@Mixin(targets = "com.greymerk.roguelike.editor.WorldEditor")
abstract class MazmorraEsperaMixin {
	@WrapOperation(method = "isChunkLoaded", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunk(II)Z"))
	private boolean calvoscraft$torreLista(Level nivel, int x, int z, Operation<Boolean> pedida) {
		return Mazmorras.lista(nivel, x, z, 2) && pedida.call(nivel, x, z);
	}

	/** Se llama para cada una de las nueve zonas que rodean la sala. */
	@WrapOperation(method = "surroundingChunksLoaded", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunk(II)Z"))
	private boolean calvoscraft$salaLista(Level nivel, int x, int z, Operation<Boolean> pedida) {
		return Mazmorras.lista(nivel, x, z, 1) && pedida.call(nivel, x, z);
	}
}
