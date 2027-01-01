package gg.calvos.craft.mixin.jei;

import mezz.jei.library.gui.recipes.RecipeLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** La experiencia de un horno, con coma: «0,7 EXP», y no «0.7 EXP». */
@Pseudo
@Mixin(value = RecipeLayout.class, remap = false)
abstract class RecipeLayoutMixin {
	@ModifyArg(method = "addCookingExperienceText", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"), index = 1)
	private Object[] calvoscraft$coma(Object[] cuanta) {
		return new Object[]{String.valueOf(cuanta[0]).replaceFirst("\\.0$", "").replace('.', ',')};
	}
}
