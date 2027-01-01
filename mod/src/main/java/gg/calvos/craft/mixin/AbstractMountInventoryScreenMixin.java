package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractMountInventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractMountInventoryScreen.class)
abstract class AbstractMountInventoryScreenMixin implements Recipiente.Jinete {
	@Shadow
	@Final
	protected LivingEntity mount;

	@Override
	public LivingEntity calvoscraft$montura() {
		return this.mount;
	}

	/** La montura, en el medio de su recuadro; las más altas que un caballo, como el camello, más pequeñas, para que se vean enteras. */
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"))
	private void calvoscraft$montura(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int lado, float sube, float x, float y, LivingEntity cual, Operation<Void> original) {
		int[] m = Recipiente.establo((AbstractContainerScreen<?>) (Object) this);
		if (m == null) {
			original.call(g, x0, y0, x1, y1, lado, sube, x, y, cual);
		} else {
			float alto = cual.getBbHeight();
			original.call(g, m[0], m[1], m[2], m[3], alto > 2 ? Math.round(lado * 1.6F / alto) : lado, sube, x, y, cual);
		}
	}
}
