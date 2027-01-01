package gg.calvos.craft.mixin;

import gg.calvos.craft.Autoguardado;
import java.util.Set;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lo mismo que hace el juego al cambiar la luz de una parte de una zona, sin darla por cambiada (ver {@link LuzIniciadaMixin}). */
@Mixin(ServerChunkCache.class)
abstract class LuzAvisadaMixin implements Autoguardado.LuzIniciada {
	@Shadow
	@Final
	public ChunkMap chunkMap;

	@Shadow
	@Final
	private Set<ChunkHolder> chunkHoldersToBroadcast;

	@Shadow
	protected abstract ChunkHolder getVisibleChunkIfPresent(long zona);

	@Override
	public void calvoscraft$luzIniciada(LightLayer capa, SectionPos parte) {
		((ChunkMapAccessor) this.chunkMap).calvoscraft$hiloDelJuego().execute(() -> {
			ChunkHolder zona = this.getVisibleChunkIfPresent(parte.chunk().pack());
			if (zona == null) {
				return;
			}
			Autoguardado.luzIgual = true;
			try {
				if (zona.sectionLightChanged(capa, parte.y())) {
					this.chunkHoldersToBroadcast.add(zona);
				}
			} finally {
				Autoguardado.luzIgual = false;
			}
		});
	}
}
