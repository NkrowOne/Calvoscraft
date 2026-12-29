package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.MenusPropios;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * JEI pone su lista de objetos, su buscador y sus botones junto a cualquier cofre. En los menús del servidor estorban.
 * No es obligatorio: si alguien lleva otra versión de JEI, el juego arranca igual y solo vuelve a verse la lista.
 */
@Pseudo
@Mixin(targets = "mezz.jei.library.gui.helpers.ScreenHelper", remap = false)
abstract class ScreenHelperMixin {
	@Inject(method = "getGuiProperties", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinRecetas(Screen pantalla, CallbackInfoReturnable<Optional<?>> cir) {
		if (MenusPropios.es(pantalla)) {
			cir.setReturnValue(Optional.empty());
		}
	}
}
