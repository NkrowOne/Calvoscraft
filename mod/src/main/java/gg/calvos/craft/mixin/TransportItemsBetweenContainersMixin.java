package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un gólem de cobre traído de fuera no saca nada de los cofres de la parcela. */
@Mixin(TransportItemsBetweenContainers.class)
abstract class TransportItemsBetweenContainersMixin {
	@ModifyReturnValue(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;)Z", at = @At("RETURN"))
	private boolean calvoscraft$empieza(boolean puede, ServerLevel nivel, PathfinderMob quien) {
		return puede && !Obra.ajeno(quien);
	}

	@ModifyReturnValue(method = "canStillUse(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;J)Z", at = @At("RETURN"))
	private boolean calvoscraft$sigue(boolean puede, ServerLevel nivel, PathfinderMob quien, long ahora) {
		return puede && !Obra.ajeno(quien);
	}
}
