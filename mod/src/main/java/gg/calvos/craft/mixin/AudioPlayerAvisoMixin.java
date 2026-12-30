package gg.calvos.craft.mixin;

import gg.calvos.craft.Bedrock;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** «Activa el chat de voz para oírlo» no tiene sentido en Bedrock: allí la música la pone {@link gg.calvos.craft.juego.Musica}. */
@Pseudo
@Mixin(targets = "de.maxhenkel.audioplayer.utils.ChatUtils", remap = false)
abstract class AudioPlayerAvisoMixin {
	@Inject(method = "sendEnableVoicechatMessage", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$soloJava(ServerPlayer j, CallbackInfo ci) {
		if (Bedrock.es(j)) {
			ci.cancel();
		}
	}
}
