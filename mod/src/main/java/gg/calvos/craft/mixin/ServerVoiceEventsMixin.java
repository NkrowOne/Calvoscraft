package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Voz;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La voz va por su propio puerto, donde EasyAuth no llega: la clave para usarla no se entrega hasta iniciar sesión. */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.server.ServerVoiceEvents", remap = false)
abstract class ServerVoiceEventsMixin implements Voz.Centralita {
	@Shadow
	@Final
	private Map<UUID, Integer> clientCompatibilities;

	@Shadow
	public abstract void playerLoggedOut(ServerPlayer j);

	@Shadow
	public abstract void initializePlayerConnection(ServerPlayer j);

	@Inject(method = "initializePlayerConnection", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$soloIdentificados(ServerPlayer j, CallbackInfo ci) {
		if (!Voz.admitir(this, j)) {
			ci.cancel();
		}
	}

	@Override
	public void calvoscraft$conectar(ServerPlayer j) {
		this.initializePlayerConnection(j);
	}

	/** Como si se fuera del servidor, pero sin olvidar la versión de su programa: solo la dice una vez. */
	@Override
	public void calvoscraft$cortar(ServerPlayer j) {
		Integer version = this.clientCompatibilities.get(j.getUUID());
		this.playerLoggedOut(j);
		if (version != null) {
			this.clientCompatibilities.put(j.getUUID(), version);
		}
	}
}
