package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un lienzo solo lo pinta quien puede construir donde está. */
@Pseudo
@Mixin(targets = "eu.pb4.polydecorations.entity.CanvasEntity")
abstract class LienzoMixin {
	@Inject(method = "onUsed", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$conPermiso(ServerPlayer j, @Coerce Object clic, int x, int y, CallbackInfo ci) {
		if (!Proteccion.puedeTocar(j, ((Entity) (Object) this).blockPosition())) {
			ci.cancel();
		}
	}
}
