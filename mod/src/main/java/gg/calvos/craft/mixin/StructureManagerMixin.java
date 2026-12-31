package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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

	/** Lo mismo con el trozo en el que está el jugador, si aún no se ha terminado de crear: todavía no hay nada que encontrar. */
	@Inject(
		method = {
			"startsForStructure(IILjava/util/function/Predicate;)Ljava/util/List;",
			"startsForStructure(IILnet/minecraft/world/level/levelgen/structure/Structure;)Ljava/util/List;"
		},
		at = @At("HEAD"),
		cancellable = true
	)
	private void calvoscraft$sinTerreno(CallbackInfoReturnable<List<StructureStart>> cir, @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int z) {
		if (this.calvoscraft$falta(x, z)) {
			cir.setReturnValue(List.of());
		}
	}

	@Inject(method = "getAllStructuresAt(III)Ljava/util/Map;", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$ningunaSinTerreno(int x, int y, int z, CallbackInfoReturnable<Map<Structure, LongSet>> cir) {
		if (this.calvoscraft$falta(x >> 4, z >> 4)) {
			cir.setReturnValue(Map.of());
		}
	}

	@Unique
	private boolean calvoscraft$falta(int x, int z) {
		return this.level instanceof ServerLevel nivel && nivel.getServer().isSameThread() && nivel.getChunkSource().getChunkForLighting(x, z) == null;
	}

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
