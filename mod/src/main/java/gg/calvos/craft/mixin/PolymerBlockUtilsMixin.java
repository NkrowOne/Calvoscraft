package gg.calvos.craft.mixin;

import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;
import gg.calvos.craft.ciudad.Muebles;
import gg.calvos.craft.ciudad.Tumbas;
import gg.calvos.craft.juego.Miniaturas;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Quien no ve los modelos recibe muebles de bloques normales, y choca con ellos y no con los otros. */
@Mixin(value = PolymerBlockUtils.class, remap = false)
abstract class PolymerBlockUtilsMixin {
	@Inject(
		method = "getBlockStateSafely(Leu/pb4/polymer/core/api/block/PolymerBlock;Lnet/minecraft/world/level/block/state/BlockState;ILnet/fabricmc/fabric/api/networking/v1/context/PacketContext;)Lnet/minecraft/world/level/block/state/BlockState;",
		at = @At("HEAD"), cancellable = true
	)
	private static void calvoscraft$normal(PolymerBlock bloque, BlockState estado, int vueltas, PacketContext quien, CallbackInfoReturnable<BlockState> r) {
		if (quien != null && Muebles.sinModelos(quien)) {
			BlockState normal = Tumbas.es(estado) ? Tumbas.disfraz(estado, quien) : Miniaturas.es(estado) ? Miniaturas.disfraz(estado, quien) : null;
			if (normal == null && !Tumbas.es(estado)) {
				normal = Muebles.normal(estado, quien);
			}
			if (normal != null) {
				r.setReturnValue(normal);
			}
		}
	}
}
