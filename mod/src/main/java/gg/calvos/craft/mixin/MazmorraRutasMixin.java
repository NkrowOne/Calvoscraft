package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Mazmorras;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Por cada bloque que cambia, el juego pregunta a todas las criaturas del mundo si les estropea el camino. Al levantar una
 * sala son miles de bloques, y en eso se iba más de la mitad del tiempo. Está bajo tierra y recién creada: si a alguna le
 * afecta, busca otro camino por sí sola al quedarse parada.
 */
@Mixin(ServerLevel.class)
abstract class MazmorraRutasMixin {
	@WrapOperation(
		method = "sendBlockUpdated",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Z")
	)
	private boolean calvoscraft$sinPreguntar(VoxelShape antes, VoxelShape ahora, BooleanOp distintas, Operation<Boolean> cambia) {
		return !Mazmorras.construyendo() && cambia.call(antes, ahora, distintas);
	}
}
