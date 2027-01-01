package gg.calvos.craft.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.calvos.craft.cliente.Postura;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El saxofón, el violín y la gaita, mientras se tocan, van con el cuerpo y no en la mano. */
@Mixin(PlayerItemInHandLayer.class)
abstract class PlayerItemInHandLayerMixin {
	@Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$instrumento(AvatarRenderState s, ItemStackRenderState objeto, ItemStack pila, HumanoidArm brazo, PoseStack pose, SubmitNodeCollector salida, int luz, CallbackInfo ci) {
		if (Postura.pintar(s, ((RenderLayer<?, ?>) (Object) this).getParentModel(), brazo, pose, salida, luz)) {
			ci.cancel();
		}
	}
}
