package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Figuras;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Para iluminar las tormentas, Iris buscaba un rayo entre todas las entidades en cada fotograma. En la ciudad son más de mil quinientas. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.IrisExclusiveUniforms", remap = false)
abstract class RayosDeIrisMixin {
	@WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"), require = 0)
	private static Iterable<Entity> calvoscraft$rayos(ClientLevel nivel, Operation<Iterable<Entity>> juego) {
		return Figuras.rayos(nivel, juego.call(nivel));
	}
}
