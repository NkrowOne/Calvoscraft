package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * El botón de donar de los ajustes gráficos de Sodium se oculta siempre, como si ya se hubiera pulsado su «x».
 * No basta con dejarlo oculto en su archivo de ajustes: Sodium lo restablece la primera vez que se abre en cada ordenador.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.widgets.DonationButtonWidget", remap = false)
abstract class SodiumDonativosMixin {
	@ModifyVariable(method = "updateDisplay", at = @At("HEAD"), argsOnly = true, require = 0)
	private boolean calvoscraft$sinBoton(boolean visible) {
		return false;
	}
}
