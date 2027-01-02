package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.geysermc.geyser.entity.type.player.PlayerEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Cada vez que se repasa el nombre de alguien en la lista (PlayerListMixin), Geyser volvía a mandar a Bedrock su skin entera: 31 KB por persona cada cinco segundos, para nada.
 * Quien ya está en la lista no se manda otra vez; los cambios de skin van aparte.
 */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.translator.protocol.java.entity.player.JavaPlayerInfoUpdateTranslator", remap = false)
abstract class BedrockListaMixin {
	@WrapOperation(
		method = "translate(Lorg/geysermc/geyser/session/GeyserSession;Lorg/geysermc/mcprotocollib/protocol/packet/ingame/clientbound/ClientboundPlayerInfoUpdatePacket;)V",
		at = @At(value = "INVOKE", target = "Lorg/geysermc/geyser/util/PlayerListUtils;shouldLimitPlayerListEntries(Lorg/geysermc/geyser/session/GeyserSession;)Z"), require = 0
	)
	private boolean calvoscraft$yaEsta(GeyserSession sesion, Operation<Boolean> original, @Local PlayerEntity quien) {
		return original.call(sesion) || quien.isListed();
	}
}
