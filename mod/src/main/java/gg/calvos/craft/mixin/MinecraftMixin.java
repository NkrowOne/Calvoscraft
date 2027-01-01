package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Solista;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.GameLoadCookie;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow private volatile boolean running;

	/** Al cerrar la ventana dentro del servidor, el juego soltaba sus recursos y volvía a cargar los demás mientras se cerraba. No servía de nada, y a veces terminaba con un error al leer una letra ya borrada. */
	@Inject(method = "reloadResourcePacks(ZLnet/minecraft/client/GameLoadCookie;)Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$yaSeCierra(boolean error, GameLoadCookie galleta, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		if (!this.running) {
			cir.setReturnValue(CompletableFuture.completedFuture(null));
		}
	}

	/** Mientras se toca un instrumento, los números y los botones del ratón son suyos. */
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void calvoscraft$gasta(CallbackInfo ci) {
		Solista.gastaTeclas();
	}

	/** Ni rompe lo que tenga delante por dejar pulsado el otro botón. */
	@ModifyVariable(method = "continueAttack", at = @At("HEAD"), argsOnly = true)
	private boolean calvoscraft$noRompe(boolean pulsa) {
		return pulsa && !Solista.ocupado();
	}

	/** Con un instrumento de viento, de arco o de cuerda en la mano, el clic derecho es para tocarlo. */
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$toca(CallbackInfo ci) {
		if (Solista.usa()) {
			ci.cancel();
		}
	}
}
