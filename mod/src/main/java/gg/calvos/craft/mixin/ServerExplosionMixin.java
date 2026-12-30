package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Juegos;
import gg.calvos.craft.juego.Proteccion;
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
	private void calvoscraft$ciudadIntacta(List<BlockPos> bloques, Operation<Void> original) {
		original.call(this.calvoscraft$fuera(bloques));
	}

	@WrapMethod(method = "createFire")
	private void calvoscraft$sinFuego(List<BlockPos> bloques, Operation<Void> original) {
		original.call(this.calvoscraft$fuera(bloques));
	}

	@Unique
	private List<BlockPos> calvoscraft$fuera(List<BlockPos> bloques) {
		boolean juegos = this.level.dimension() == Juegos.MUNDO;
		return bloques.stream().filter(p -> !juegos && !Proteccion.ciudad(this.level, p.getX(), p.getZ())).collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
	}
}
