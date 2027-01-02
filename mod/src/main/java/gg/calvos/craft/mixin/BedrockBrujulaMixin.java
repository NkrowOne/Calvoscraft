package gg.calvos.craft.mixin;

import org.cloudburstmc.nbt.NbtMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Las brújulas que apuntan a un sitio, como la de la tumba. Al cambiar de mundo, Geyser olvida a dónde apuntaban; si el juego pregunta por una de antes, contesta que no la encuentra con un dato vacío
 * que no sabe escribir, y echaba al jugador.
 */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.PositionTrackingDBServerBroadcastPacket", remap = false)
abstract class BedrockBrujulaMixin {
	@Shadow
	private NbtMap tag;

	@Inject(method = "<init>", at = @At("RETURN"), require = 0)
	private void calvoscraft$conDato(CallbackInfo ci) {
		this.tag = NbtMap.EMPTY;
	}
}
