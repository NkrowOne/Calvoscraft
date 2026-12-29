package gg.calvos.craft.mixin;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Lithostitched (cuatro veces por segundo) y los logros (una vez por segundo) miran en qué estructura está cada jugador.
 * Si el trozo donde empieza no estaba listo, el servidor entero se detenía a esperarlo: eran los parones de varios segundos
 * al llegar lejos con un portal. Esa estructura se tiene en cuenta en cuanto su trozo está cargado, sin detener a nadie.
 */
@Mixin(StructureManager.class)
abstract class StructureManagerMixin {
	@Shadow
	@Final
	private LevelAccessor level;

	@ModifyVariable(method = "fillStartsForStructure", at = @At("HEAD"), argsOnly = true)
	private LongSet calvoscraft$sinEsperar(LongSet origenes) {
		// Al generar terreno no se llega con el mundo, sino con la región que se está generando: ahí no se toca nada.
		if (!(this.level instanceof ServerLevel nivel) || !nivel.getServer().isSameThread()) {
			return origenes;
		}
		LongSet listos = null;
		for (LongIterator i = origenes.iterator(); i.hasNext(); ) {
			long origen = i.nextLong();
			ChunkPos c = ChunkPos.unpack(origen);
			if (nivel.getChunkSource().getChunkForLighting(c.x(), c.z()) == null) {
				if (listos == null) {
					listos = new LongOpenHashSet(origenes);
				}
				listos.remove(origen);
			}
		}
		return listos == null ? origenes : listos;
	}
}
