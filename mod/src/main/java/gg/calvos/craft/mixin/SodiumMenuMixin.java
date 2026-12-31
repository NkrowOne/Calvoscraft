package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.GraficosDeLosMods;
import net.caffeinemc.mods.sodium.client.config.structure.OptionPage;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** En «Gráficos» se abre nuestro menú, con el aspecto de los demás, en vez del de Sodium. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen", remap = false)
abstract class SodiumMenuMixin {
	@Inject(method = "createScreen(Lnet/minecraft/client/gui/screens/Screen;Lnet/caffeinemc/mods/sodium/client/config/structure/OptionPage;)Lnet/minecraft/client/gui/screens/Screen;", at = @At(value = "RETURN"), cancellable = true, require = 0)
	private static void calvoscraft$menu(Screen anterior, OptionPage pagina, CallbackInfoReturnable<Screen> cir) {
		// Si su archivo de ajustes está dañado, antes hay que pasar por su aviso.
		if (cir.getReturnValue() instanceof net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen) {
			Screen nuestro = GraficosDeLosMods.abre(anterior, pagina);
			if (nuestro != null) {
				cir.setReturnValue(nuestro);
			}
		}
	}
}
