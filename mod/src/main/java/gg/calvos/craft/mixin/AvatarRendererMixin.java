package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Ademanes;
import gg.calvos.craft.cliente.CapaEspalda;
import gg.calvos.craft.cliente.Manos;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lo que lleva a la espalda cada jugador, sus manos al tocar el piano y los gestos de los vecinos. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void calvoscraft$espalda(Avatar quien, AvatarRenderState s, float parcial, CallbackInfo ci) {
		CapaEspalda.preparar(quien, s);
		Manos.preparar(quien, s);
		Ademanes.preparar(quien, s);
	}
}
