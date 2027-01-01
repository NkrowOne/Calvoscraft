package gg.calvos.craft.mixin;

import gg.calvos.craft.red.PideGentePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Emotecraft se conecta por su cuenta a un servicio externo al entrar en cualquier servidor y le envía a quién tienes cerca, sin opción para evitarlo. Aquí no hace falta: los gestos los
 * reparte nuestro servidor. Con esto no se conecta ni ofrece volver a conectarse en la rueda de gestos. En los demás servidores no cambia nada.
 */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.online.OnlineEmotes", remap = false)
abstract class EmotecraftExternoMixin {
	@Inject(method = "isWorldShared", at = @At("HEAD"), cancellable = true, require = 0)
	private static void calvoscraft$soloNuestroServidor(CallbackInfoReturnable<Boolean> cir) {
		if (Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(PideGentePayload.TYPE)) {
			cir.setReturnValue(false);
		}
	}
}
