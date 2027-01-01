package gg.calvos.craft.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.calvos.craft.cliente.Postura;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El instrumento propio se mueve con la música, y el arco del violín, con cada nota. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsAndItemsRendererMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$instrumento(PlayerRenderState jugador, FirstPersonHandsAndItemsRenderState manos, float parcial, float mira, InteractionHand mano, float golpe, ItemStack pila, float quita, PoseStack pose, SubmitNodeCollector salida, int luz, CallbackInfo ci) {
		if (Postura.enPrimeraPersona(jugador.avatarRenderState, manos, mano, quita, pose, salida, luz)) {
			ci.cancel();
		}
	}
}
