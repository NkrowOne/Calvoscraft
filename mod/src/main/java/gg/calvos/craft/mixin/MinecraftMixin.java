package gg.calvos.craft.mixin;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.GameLoadCookie;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Al cerrar la ventana dentro del servidor, el juego soltaba sus recursos y volvía a cargar los demás mientras se cerraba. No servía de nada, y a veces terminaba con un error al leer una letra ya borrada. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow private volatile boolean running;

	@Inject(method = "reloadResourcePacks(ZLnet/minecraft/client/GameLoadCookie;)Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$yaSeCierra(boolean error, GameLoadCookie galleta, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		if (!this.running) {
			cir.setReturnValue(CompletableFuture.completedFuture(null));
		}
	}
}
