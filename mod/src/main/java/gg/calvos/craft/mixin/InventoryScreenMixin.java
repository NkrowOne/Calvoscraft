package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** El personaje, un poco más arriba en su escenario: debajo va su título y, encima, caben los gorros altos sin cortarse. */
@Mixin(InventoryScreen.class)
abstract class InventoryScreenMixin {
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"))
	private void calvoscraft$escenario(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int lado, float sube, float raton, float altura, LivingEntity quien, Operation<Void> suyo) {
		if (Recipiente.lleva((InventoryScreen) (Object) this)) {
			suyo.call(g, x0, y0 - 7, x1 + 1, y1 - 1, lado - 1, sube, raton, altura, quien);
		} else {
			suyo.call(g, x0, y0, x1, y1, lado, sube, raton, altura, quien);
		}
	}
}
