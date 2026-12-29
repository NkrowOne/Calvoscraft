package rodaje.servidor;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import rodaje.mixin.ConexionAcceso;

/** Conexión de un actor: no hay nadie al otro lado, así que todo lo que se le manda se pierde. */
final class Cable extends Connection {
	Cable() {
		super(PacketFlow.SERVERBOUND);
		((ConexionAcceso) (Object) this).rodaje$canal(new EmbeddedChannel());
	}

	@Override
	public void send(Packet<?> p, ChannelFutureListener l, boolean ya) {
	}

	@Override
	public void setReadOnly() {
	}

	@Override
	public void handleDisconnection() {
	}

	@Override
	public void setListenerForServerboundHandshake(PacketListener l) {
	}

	@Override
	public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> i, T l) {
	}

	@Override
	public void setupOutboundProtocol(ProtocolInfo<?> i) {
	}

	@Override
	public void flushChannel() {
	}
}
