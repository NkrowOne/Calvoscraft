package gg.calvos.craft.mixin;

import eu.pb4.polydex.api.v1.recipe.PolydexCategory;
import eu.pb4.polydex.api.v1.recipe.PolydexPageUtils;
import gg.calvos.craft.juego.VentanasDeMods;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El botón de recetas de la olla abre las nuestras. */
@Pseudo
@Mixin(value = PolydexPageUtils.class, remap = false)
abstract class RecetasDeModsMixin {
	@Inject(method = "openCategoryUi", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$nuestras(ServerPlayer j, PolydexCategory cuales, Runnable volver, CallbackInfoReturnable<Boolean> cir) {
		if (VentanasDeMods.recetas(j, cuales, volver)) {
			cir.setReturnValue(true);
		}
	}
}
