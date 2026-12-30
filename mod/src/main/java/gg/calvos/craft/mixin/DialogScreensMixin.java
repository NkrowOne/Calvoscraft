package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.VentanaPropia;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.dialog.DialogScreens;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.MultiActionDialog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las ventanas de CalvosCraft se dibujan con nuestro diseño. Las de otros servidores, como siempre. */
@Mixin(DialogScreens.class)
abstract class DialogScreensMixin {
	@Inject(method = "createFromData", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$propia(Dialog dialogo, Screen anterior, DialogConnectionAccess conexion, CallbackInfoReturnable<DialogScreen<?>> cir) {
		if (dialogo instanceof MultiActionDialog m && VentanaPropia.es(m)) {
			cir.setReturnValue(new VentanaPropia(anterior, m, conexion));
		}
	}
}
