package gg.calvos.craft.mixin;

import eu.pb4.graves.grave.Grave;
import gg.calvos.craft.juego.MenuTumba;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La tumba se abre con nuestro menú. El del mod queda para las órdenes de administración, que hacen más cosas. */
@Mixin(value = Grave.class, remap = false)
abstract class GraveMixin {
	@Inject(method = "openUi", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$menu(ServerPlayer j, boolean modificar, boolean traer, CallbackInfo c) {
		if (MenuTumba.abrir(j, (Grave) (Object) this, modificar, traer)) {
			c.cancel();
		}
	}
}
