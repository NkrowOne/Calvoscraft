package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Nombres;
import java.util.Collection;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solstice solo aplica /ignorar a los mensajes privados, al correo y a los viajes: PlayerListMixin lo extiende al chat. */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.modules.ignore.IgnoreModule", remap = false)
abstract class SolsticeIgnorarMixin {
	@Shadow
	public abstract boolean isIgnoring(ServerPlayer jugador, ServerPlayer otro);

	@Inject(method = "init", at = @At("RETURN"))
	private void calvoscraft$compartir(CallbackInfo ci) {
		Nombres.ignorados = this::isIgnoring;
		Nombres.ignoradosDe = (quien, autor) -> {
			try {
				Object datos = this.getClass().getMethod("getPlayerData", UUID.class).invoke(this, quien);
				return ((Collection<?>) datos.getClass().getField("ignoredPlayers").get(datos)).contains(autor);
			} catch (ReflectiveOperationException | RuntimeException e) {
				return false; // Si una versión nueva cambia por dentro, solo cuenta para quien está conectado.
			}
		};
	}
}
