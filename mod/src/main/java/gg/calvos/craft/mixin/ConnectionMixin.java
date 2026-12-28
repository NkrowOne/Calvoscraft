package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Acceso;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Connection.class)
abstract class ConnectionMixin {
	/** EasyAuth descarta los clics de quien aún no ha entrado; los botones de nuestras ventanas se atienden antes. */
	@WrapOperation(
		method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V")
	)
	private void calvoscraft$boton(Packet<?> paquete, PacketListener oyente, Operation<Void> original) {
		if (paquete instanceof ServerboundCustomClickActionPacket clic && clic.id().getNamespace().equals(CalvosCraft.ID) && oyente instanceof ServerGamePacketListenerImpl juego) {
			CalvosCraft.servidor().execute(() -> {
				if (!juego.player.hasDisconnected()) {
					Acceso.pulsar(juego.player, clic.id(), clic.payload().orElse(null));
				}
			});
			return;
		}
		original.call(paquete, oyente);
	}
}
