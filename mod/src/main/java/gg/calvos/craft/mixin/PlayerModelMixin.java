package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Ademanes;
import gg.calvos.craft.cliente.Manos;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los brazos de quien toca el piano, y los gestos de los vecinos. */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void calvoscraft$manos(AvatarRenderState s, CallbackInfo ci) {
		Manos.poner((PlayerModel) (Object) this, s);
		Ademanes.poner((PlayerModel) (Object) this, s);
	}
}
