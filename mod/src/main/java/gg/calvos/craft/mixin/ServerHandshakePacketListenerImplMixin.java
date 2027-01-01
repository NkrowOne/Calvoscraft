package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.AccesoLauncher;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.handshake.ClientIntent;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.network.protocol.status.StatusProtocols;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerHandshakePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CalvosCraft Launcher pregunta por los amigos como quien mira el estado del servidor: aquí se separan las dos cosas. */
@Mixin(ServerHandshakePacketListenerImpl.class)
abstract class ServerHandshakePacketListenerImplMixin {
	@Shadow
	@Final
	private MinecraftServer server;
	@Shadow
	@Final
	private Connection connection;

	@Inject(method = "handleIntention", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$amigos(ClientIntentionPacket p, CallbackInfo ci) {
		if (p.intention() == ClientIntent.STATUS && AccesoLauncher.es(p.hostName())) {
			this.connection.setupOutboundProtocol(StatusProtocols.CLIENTBOUND);
			this.connection.setupInboundProtocol(StatusProtocols.SERVERBOUND, new AccesoLauncher.Escucha(this.server, this.connection, p.hostName()));
			ci.cancel();
		}
	}
}
