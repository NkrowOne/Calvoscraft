package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SmithingScreen.class)
abstract class SmithingScreenMixin {
	/** El maniquí, en el medio de su recuadro. */
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;entity(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FLorg/joml/Vector3fc;Lorg/joml/Quaternionfc;Lorg/joml/Quaternionfc;IIII)V"))
	private void calvoscraft$maniqui(GuiGraphicsExtractor g, EntityRenderState cual, float lado, Vector3fc donde, Quaternionfc giro, Quaternionfc camara, int x0, int y0, int x1, int y1, Operation<Void> original) {
		int dx = Recipiente.lleva((Screen) (Object) this) ? 1 : 0;
		original.call(g, cual, lado, donde, giro, camara, x0 + dx, y0 - 8 * dx, x1 + dx, y1 - 8 * dx);
	}
}
