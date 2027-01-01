package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.cliente.Disfraces;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.helpers.IStackHelper;
import mezz.jei.common.transfer.RecipeTransferOperationsResult;
import mezz.jei.common.transfer.RecipeTransferUtil;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Con qué se puede hacer una receta: sin los objetos propios del servidor, que el cliente ve como papel, palos y demás. */
@Pseudo
@Mixin(value = RecipeTransferUtil.class, remap = false)
abstract class RecipeTransferUtilMixin {
	@ModifyVariable(method = "getRecipeTransferOperations", at = @At("HEAD"), argsOnly = true)
	private static Map<Slot, ItemStack> calvoscraft$sinDisfraces(Map<Slot, ItemStack> hay) {
		Map<Slot, ItemStack> valen = new HashMap<>(hay);
		valen.values().removeIf(Disfraces::es);
		return valen;
	}

	/** JEI, si no llevas ninguno de un ingrediente, solo cuenta ese; aquí, también los que llevas pero no bastan. */
	@ModifyReturnValue(method = "getRecipeTransferOperations", at = @At("RETURN"))
	private static RecipeTransferOperationsResult calvoscraft$cuantosFaltan(RecipeTransferOperationsResult r, IStackHelper objetos, Map<Slot, ItemStack> hay, List<IRecipeSlotView> piden, List<Slot> rejilla) {
		if (!r.missingItems.isEmpty()) {
			List<IRecipeSlotView> resto = piden.stream().filter(v -> !r.missingItems.contains(v)).toList();
			if (resto.size() < piden.size()) {
				r.missingItems.addAll(RecipeTransferUtil.getRecipeTransferOperations(objetos, hay, resto, rejilla.subList(0, resto.size())).missingItems);
			}
		}
		return r;
	}
}
