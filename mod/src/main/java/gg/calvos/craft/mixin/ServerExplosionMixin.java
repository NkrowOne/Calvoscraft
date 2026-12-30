package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Proteccion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Se filtra al aplicar la explosión y no al calcularla: Lithium hace ese cálculo a su manera. */
@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@WrapMethod(method = "interactWithBlocks")
	private void calvoscraft$intactos(List<BlockPos> bloques, Operation<Void> original) {
		original.call(this.calvoscraft$expuestos(bloques));
	}

	@WrapMethod(method = "createFire")
	private void calvoscraft$sinFuego(List<BlockPos> bloques, Operation<Void> original) {
		original.call(this.calvoscraft$expuestos(bloques));
	}

	/** En una lista nueva y modificable: el juego la baraja. */
	@Unique
	private List<BlockPos> calvoscraft$expuestos(List<BlockPos> bloques) {
		List<BlockPos> quedan = new ArrayList<>(bloques);
		quedan.removeIf(p -> Proteccion.aPruebaDeBombas(this.level, p));
		return quedan;
	}
}
