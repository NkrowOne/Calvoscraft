package gg.calvos.craft.mixin;

import fr.rakambda.fallingtree.common.leaf.LeafBreakingHandler;
import fr.rakambda.fallingtree.common.leaf.LeafBreakingSchedule;
import gg.calvos.craft.juego.Cruce;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FallingTree cargaba, o generaba, la zona de cada hoja que iba a caer y detenía el servidor varios segundos. Pasaba sin talar nada:
 * basta con que se genere un bosque. Donde aún no se puede mirar sin esperar, la hoja cae más tarde, al ritmo normal del juego.
 */
@Pseudo
@Mixin(value = LeafBreakingHandler.class, remap = false)
abstract class HojasEsperaMixin {
	@Shadow
	@Final
	private Set<LeafBreakingSchedule> scheduledLeavesBreaking;

	@Inject(method = "onServerTick", at = @At("HEAD"))
	private void calvoscraft$soloCargadas(CallbackInfo ci) {
		this.scheduledLeavesBreaking.removeIf(h -> {
			if (h.getRemainingTicks() > 0) {
				return false;
			}
			ChunkPos zona = ChunkPos.containing((BlockPos) h.getBlockPos().getRaw());
			return !Cruce.lista((Level) h.getLevel().getRaw(), zona.x(), zona.z(), 1);
		});
	}
}
