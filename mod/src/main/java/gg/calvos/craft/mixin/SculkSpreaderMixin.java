package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Crecer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.SculkSpreader;
import org.spongepowered.asm.mixin.Mixin;

/** El sculk no se extiende fuera de la zona de su catalizador. */
@Mixin(SculkSpreader.class)
abstract class SculkSpreaderMixin {
	@WrapMethod(method = "updateCursors")
	private void calvoscraft$enSuZona(LevelAccessor nivel, BlockPos origen, RandomSource azar, boolean vetas, Operation<Void> original) {
		if (nivel instanceof Level mundo) {
			Crecer.enSuZona(mundo, origen, () -> original.call(nivel, origen, azar, vetas));
		} else {
			original.call(nivel, origen, azar, vetas);
		}
	}
}
