package gg.calvos.craft.mixin;

import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.PlayerActionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cuando el juego dice que ya ha cambiado de mundo, los carteles de arriba se ponen otra vez: {@link BedrockJefeMixin}. */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.translator.protocol.bedrock.entity.player.BedrockPlayerActionTranslator", remap = false)
abstract class BedrockLlegadaMixin {
	@Inject(
		method = "translate(Lorg/geysermc/geyser/session/GeyserSession;Lorg/geysermc/geyser/shaded/org/cloudburstmc/protocol/bedrock/packet/PlayerActionPacket;)V",
		at = @At("HEAD"), require = 0
	)
	private void calvoscraft$llega(GeyserSession s, PlayerActionPacket p, CallbackInfo c) {
		if (p.getAction() == PlayerActionType.DIMENSION_CHANGE_SUCCESS) {
			s.getEntityCache().updateBossBars();
		}
	}
}
