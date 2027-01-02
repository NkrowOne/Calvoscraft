package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.authlib.GameProfile;
import gg.calvos.craft.cliente.PielesPropias;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Quien juega en Bedrock se ve con su skin en el mundo, en la lista, en el chat y en los menús. */
@Mixin(PlayerInfo.class)
abstract class PlayerInfoMixin {
	@Shadow
	@Final
	private GameProfile profile;

	@ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
	private PlayerSkin calvoscraft$deBedrock(PlayerSkin suya) {
		return PielesPropias.de(this.profile.id(), suya);
	}
}
