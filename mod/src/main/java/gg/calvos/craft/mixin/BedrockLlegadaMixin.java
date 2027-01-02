package gg.calvos.craft.mixin;

import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BossBar;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.ServerboundLoadingScreenPacketType;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.BedrockPacketHandler;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.ServerboundLoadingScreenPacket;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.common.PacketSignal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Los carteles de arriba (misión, juego, jefe) cuelgan en Bedrock de una criatura invisible. La que llega con la pantalla de carga delante se pierde a veces, y el cartel con ella:
 * al cerrarse esa pantalla se mandan otra vez. Sin quitarlos antes, que así no parpadea el que sí estaba. Visto en un Bedrock de verdad: 20 salidas de un juego de 20, y antes, la mitad.
 */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.network.bedrock.LoggingPacketHandler", remap = false)
abstract class BedrockLlegadaMixin implements BedrockPacketHandler {
	@Shadow
	@Final
	protected GeyserSession session;

	/** Geyser no atiende este aviso. */
	@Override
	public PacketSignal handle(ServerboundLoadingScreenPacket p) {
		if (p.getType() == ServerboundLoadingScreenPacketType.END_LOADING_SCREEN) {
			this.session.executeInEventLoop(() -> ((BedrockJefeMixin) this.session.getEntityCache()).calvoscraft$carteles().values().forEach(BossBar::addBossBar));
		}
		return PacketSignal.HANDLED;
	}
}
