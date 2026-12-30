package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Administradores;
import net.minecraft.server.players.UserBanList;
import net.minecraft.server.players.UserBanListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A un administrador principal no se le bloquea: antes hay que retirarle el rango. */
@Mixin(UserBanList.class)
abstract class UserBanListMixin {
	@Inject(method = "add(Lnet/minecraft/server/players/UserBanListEntry;)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$principal(UserBanListEntry bloqueo, CallbackInfoReturnable<Boolean> cir) {
		if (bloqueo.getUser() != null && Administradores.esPrincipal(bloqueo.getUser())) {
			cir.setReturnValue(false);
		}
	}
}
