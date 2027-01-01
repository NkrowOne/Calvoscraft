package gg.calvos.craft.mixin;

import com.mojang.blaze3d.audio.Library;
import gg.calvos.craft.cliente.Orquesta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los instrumentos usan el mismo aparato de sonido que el juego: hay que soltarlo antes de que lo cierre. */
@Mixin(Library.class)
abstract class LibraryMixin {
	@Inject(method = "init", at = @At("RETURN"))
	private void calvoscraft$abrir(CallbackInfo ci) {
		Orquesta.abrir();
	}

	@Inject(method = "cleanup", at = @At("HEAD"))
	private void calvoscraft$cerrar(CallbackInfo ci) {
		Orquesta.cerrar();
	}
}
