package gg.calvos.craft.mixin;

import gg.calvos.craft.red.TextosGeyser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Los avisos de encima de la barra de objetos, en dos renglones cuando no caben en uno. */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.translator.protocol.java.title.JavaSetActionBarTextTranslator", remap = false)
abstract class BedrockBarraMixin {
	@ModifyArg(
		method = "translate(Lorg/geysermc/geyser/session/GeyserSession;Lorg/geysermc/mcprotocollib/protocol/packet/ingame/clientbound/title/ClientboundSetActionBarTextPacket;)V",
		at = @At(value = "INVOKE", target = "Lorg/geysermc/geyser/shaded/org/cloudburstmc/protocol/bedrock/packet/SetTitlePacket;setText(Ljava/lang/CharSequence;)V"),
		require = 0
	)
	private CharSequence calvoscraft$barra(CharSequence texto) {
		return texto instanceof String s ? TextosGeyser.barra(s) : texto;
	}
}
