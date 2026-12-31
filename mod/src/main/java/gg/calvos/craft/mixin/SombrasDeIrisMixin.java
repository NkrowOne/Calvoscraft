package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.Figuras;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Lo mismo que LevelExtractorMixin, cuando Iris busca qué da sombra. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
abstract class SombrasDeIrisMixin {
	@WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"), require = 0)
	private Iterable<Entity> calvoscraft$cerca(ClientLevel nivel, Operation<Iterable<Entity>> juego, @Local(argsOnly = true) Camera camara, @Local(argsOnly = true) Frustum pantalla) {
		return Figuras.cerca(nivel, juego.call(nivel), pantalla, camara.position());
	}
}
