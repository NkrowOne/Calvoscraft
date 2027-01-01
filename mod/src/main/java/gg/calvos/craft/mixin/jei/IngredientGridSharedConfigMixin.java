package gg.calvos.craft.mixin.jei;

import mezz.jei.common.config.IngredientGridBackgroundStyle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La lista de objetos lleva un panel detrás, salvo que el jugador elija otra cosa en los ajustes: sobre el paisaje, muchos no se distinguían. */
@Pseudo
@Mixin(targets = "mezz.jei.common.config.IngredientGridSharedConfig", remap = false)
abstract class IngredientGridSharedConfigMixin {
	@Shadow @Final @Mutable private static IngredientGridBackgroundStyle defaultBackgroundStyle;

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void calvoscraft$conPanel(CallbackInfo ci) {
		defaultBackgroundStyle = IngredientGridBackgroundStyle.BACKGROUND;
	}
}
