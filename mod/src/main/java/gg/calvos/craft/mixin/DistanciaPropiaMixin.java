package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.Lejania;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** El juego carga alrededor de todos solo lo cercano: de lo demás se encarga Lejania, para quien lo pide. */
@Mixin(ChunkMap.class)
abstract class DistanciaPropiaMixin {
	@ModifyArg(method = "setServerViewDistance", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap$DistanceManager;updatePlayerTickets(I)V"))
	private int calvoscraft$soloCerca(int distancia) {
		return Math.min(distancia, Lejania.CERCA);
	}

	/** En Bedrock no hay «Alta calidad», y un móvil pide a veces más de lo que aguanta. */
	@ModifyReturnValue(method = "getPlayerViewDistance", at = @At("RETURN"))
	private int calvoscraft$bedrock(int distancia, @Local(argsOnly = true) ServerPlayer j) {
		return distancia > Lejania.CERCA && Bedrock.es(j) ? Lejania.CERCA : distancia;
	}
}
