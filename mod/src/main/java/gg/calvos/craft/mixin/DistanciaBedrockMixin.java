package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.Lejania;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A quien juega en Bedrock se le anuncia la distancia que va a recibir: si no, vería el borde del terreno en vez de la niebla. */
@Mixin(PlayerList.class)
abstract class DistanciaBedrockMixin {
	@ModifyExpressionValue(method = "placeNewPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;getViewDistance()I"))
	private int calvoscraft$anunciada(int distancia, @Local(argsOnly = true) ServerPlayer j) {
		return Bedrock.es(j) ? Math.min(distancia, Lejania.CERCA) : distancia;
	}
}
