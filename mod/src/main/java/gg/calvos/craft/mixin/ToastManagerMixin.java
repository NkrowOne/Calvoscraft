package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Tarjetas;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los logros de Minecraft, en la columna de nuestras tarjetas y con su diseño. */
@Mixin(ToastManager.class)
abstract class ToastManagerMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$logro(Toast aviso, CallbackInfo ci) {
		if (aviso instanceof AdvancementToast logro && Tarjetas.logro(((AdvancementToastAccessor) logro).calvoscraft$logro())) {
			ci.cancel();
		}
	}
}
