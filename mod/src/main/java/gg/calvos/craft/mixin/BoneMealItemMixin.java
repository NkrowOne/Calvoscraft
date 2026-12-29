package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Crecer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/** Lo que crece con polvo de hueso no sale de su zona. */
@Mixin(BoneMealItem.class)
abstract class BoneMealItemMixin {
	@WrapMethod(method = "growCrop")
	private static boolean calvoscraft$cultivo(ItemStack polvo, Level nivel, BlockPos pos, Operation<Boolean> original) {
		return Crecer.enSuZona(nivel, pos, () -> original.call(polvo, nivel, pos));
	}

	@WrapMethod(method = "growWaterPlant")
	private static boolean calvoscraft$bajoElAgua(ItemStack polvo, Level nivel, BlockPos pos, Direction cara, Operation<Boolean> original) {
		return Crecer.enSuZona(nivel, pos, () -> original.call(polvo, nivel, pos, cara));
	}
}
