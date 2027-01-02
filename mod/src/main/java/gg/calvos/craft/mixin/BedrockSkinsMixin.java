package gg.calvos.craft.mixin;

import org.geysermc.geyser.entity.type.player.AvatarEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.shaded.org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * La skin de quien acaba de entrar se descarga después de anunciarlo, así que primero viaja con una de serie. Desde Bedrock 26.70 el juego se queda con la primera que recibe de cada persona
 * de la lista: la buena llegaba y no se ponía hasta volver a entrar. Se le quita antes de la lista y se le añade ya con la suya.
 */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.util.PlayerListUtils", remap = false)
abstract class BedrockSkinsMixin {
	@Inject(method = "sendSkinUsingPlayerList", at = @At("HEAD"), require = 0)
	private static void calvoscraft$deNuevo(GeyserSession sesion, PlayerListPacket.Entry entrada, AvatarEntity quien, boolean enLaLista, CallbackInfo ci) {
		if (enLaLista) {
			PlayerListPacket fuera = new PlayerListPacket();
			fuera.setAction(PlayerListPacket.Action.REMOVE);
			PlayerListPacket.Entry suya = new PlayerListPacket.Entry(entrada.getUuid());
			suya.setAction(PlayerListPacket.Action.REMOVE);
			fuera.getEntries().add(suya);
			sesion.sendUpstreamPacket(fuera);
		}
	}
}
