package rodaje.mixin;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rodaje.cliente.Director;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class RedMixin {
	/** El servidor manda uno al acabar cada tick: cuando llega, ya ha llegado todo lo de ese tick. */
	@Inject(method = "handlePing", at = @At("TAIL"))
	private void rodaje$tick(ClientboundPingPacket p, CallbackInfo ci) {
		Director.ping(p.getId());
	}
}
