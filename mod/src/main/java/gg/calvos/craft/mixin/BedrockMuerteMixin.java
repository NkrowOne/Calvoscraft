package gg.calvos.craft.mixin;

import gg.calvos.craft.red.TextosGeyser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** La causa de la muerte, como se lee en la pantalla de herramientas/muerte_bedrock.py. */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.translator.protocol.java.entity.player.JavaPlayerCombatKillTranslator", remap = false)
abstract class BedrockMuerteMixin {
	@ModifyArg(
		method = "translate(Lorg/geysermc/geyser/session/GeyserSession;Lorg/geysermc/mcprotocollib/protocol/packet/ingame/clientbound/entity/player/ClientboundPlayerCombatKillPacket;)V",
		at = @At(value = "INVOKE", target = "Lorg/geysermc/geyser/shaded/org/cloudburstmc/protocol/bedrock/packet/DeathInfoPacket;setCauseAttackName(Ljava/lang/String;)V"),
		require = 0
	)
	private String calvoscraft$causa(String texto) {
		return TextosGeyser.causa(texto);
	}
}
