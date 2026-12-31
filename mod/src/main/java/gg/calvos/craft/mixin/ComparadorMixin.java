package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Cuando cambia lo que guarda un bloque, el juego avisa a los comparadores de los lados. Daba por cargado el trozo vecino en
 * cuanto alguien lo pedía, aunque aún se estuviera creando, y el servidor entero esperaba a que se terminara.
 */
@Mixin(Level.class)
abstract class ComparadorMixin {
	@ModifyExpressionValue(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean calvoscraft$listo(boolean pedido, @Local(ordinal = 1) BlockPos lado) {
		return pedido && (!((Object) this instanceof ServerLevel nivel) || !nivel.getServer().isSameThread()
			|| nivel.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(lado.getX()), SectionPos.blockToSectionCoord(lado.getZ())) != null);
	}
}
