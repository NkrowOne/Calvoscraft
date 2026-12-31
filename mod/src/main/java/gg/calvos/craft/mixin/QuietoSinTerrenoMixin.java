package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import gg.calvos.craft.Terreno;
import net.minecraft.advancements.triggers.PlayerTrigger;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Mientras no está lista la zona a la que ha llegado, al jugador no le pasa nada, como a un espectador (ver {@link Terreno}). */
@Mixin(ServerPlayer.class)
abstract class QuietoSinTerrenoMixin {
	@ModifyExpressionValue(method = "doTick", at = {
		@At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z", ordinal = 0),
		@At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;touchingUnloadedChunk()Z", ordinal = 0)
	})
	private boolean calvoscraft$esperando(boolean original) {
		return original || this.calvoscraft$sinTerreno();
	}

	/** Los logros por visitar un sitio miran las estructuras que hay en él. */
	@WrapWithCondition(method = "doTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/triggers/PlayerTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;)V"))
	private boolean calvoscraft$sitioListo(PlayerTrigger visita, ServerPlayer j) {
		return !this.calvoscraft$sinTerreno();
	}

	@Unique
	private boolean calvoscraft$sinTerreno() {
		ServerPlayer j = (ServerPlayer) (Object) this;
		return !Terreno.hay(j.level(), j.getX(), j.getZ());
	}
}
