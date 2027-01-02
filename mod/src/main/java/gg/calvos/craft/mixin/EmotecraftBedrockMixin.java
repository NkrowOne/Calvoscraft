package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.GestosBedrock;
import io.github.kosmx.emotes.arch.network.server.instance.PlayerNetworkInstance;
import io.github.kosmx.emotes.common.network.EmotePacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los gestos que ya van en el paquete de Bedrock no se mandan también por la extensión de Emotecraft: ver {@link GestosBedrock}. */
@Mixin(value = PlayerNetworkInstance.class, remap = false)
abstract class EmotecraftBedrockMixin {
	@Shadow
	@Final
	private ServerGamePacketListenerImpl serverGamePacketListener;

	@Inject(method = "sendPlayMessage", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$yaVaEnElPaquete(EmotePacket mensaje, CallbackInfo ci) {
		if (GestosBedrock.sobra(this.serverGamePacketListener.player, mensaje.data)) {
			ci.cancel();
		}
	}
}
