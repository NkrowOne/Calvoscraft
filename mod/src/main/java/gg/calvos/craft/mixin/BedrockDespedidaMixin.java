package gg.calvos.craft.mixin;

import gg.calvos.craft.red.TextosGeyser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Lo que se lee al salir del servidor: esa pantalla de Bedrock no entiende los colores y los escribe tal cual. */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.session.UpstreamSession", remap = false)
abstract class BedrockDespedidaMixin {
	@ModifyVariable(method = "disconnect(Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true, require = 0)
	private String calvoscraft$sinColores(String motivo) {
		return TextosGeyser.sinColores(motivo);
	}
}
