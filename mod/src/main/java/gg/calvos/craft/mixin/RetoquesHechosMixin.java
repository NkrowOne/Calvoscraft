package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Un trozo recién creado lleva una lista de retoques pendientes (agua y lava que aún no han corrido, bloques por encajar con
 * sus vecinos, cofres y otros bloques con datos aún sin montar) y los hace la primera vez que un jugador se acerca.
 * {@link ZonaLeidaMixin} deja como guardados los trozos que se leen con esa lista sin tocar; aquí, en cuanto se hacen los
 * retoques, el trozo cuenta como cambiado y se guarda sin ella.
 */
@Mixin(LevelChunk.class)
abstract class RetoquesHechosMixin {
	@Inject(method = "postProcessGeneration", at = @At("HEAD"))
	private void calvoscraft$guardarLosRetoques(ServerLevel nivel, CallbackInfo ci) {
		LevelChunk trozo = (LevelChunk) (Object) this;
		for (ShortList pendientes : trozo.getPostProcessing()) {
			if (pendientes != null && !pendientes.isEmpty()) {
				trozo.markUnsaved();
				return;
			}
		}
		// Bloques con datos que siguen como se leyeron del disco: están en la lista de sitios, pero aún no montados.
		if (trozo.getBlockEntitiesPos().size() != trozo.getBlockEntities().size()) {
			trozo.markUnsaved();
		}
	}
}
