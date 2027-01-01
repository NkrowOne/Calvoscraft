package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Encantar;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnchantmentScreen.class)
abstract class EnchantmentScreenMixin extends AbstractContainerScreen<EnchantmentMenu> {
	private EnchantmentScreenMixin(EnchantmentMenu menu, Inventory inventario, Component titulo) {
		super(menu, inventario, titulo);
	}

	@Shadow
	private void extractBook(GuiGraphicsExtractor g, int x, int y) {
	}

	/** El libro, en su sitio de nuestro marco, y los tres encantamientos, con su nombre. */
	@Inject(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/EnchantmentScreen;extractBook(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"), cancellable = true)
	private void calvoscraft$encantamientos(GuiGraphicsExtractor g, int x, int y, float a, CallbackInfo ci) {
		if (Recipiente.lleva(this)) {
			this.extractBook(g, this.leftPos, this.topPos);
			Encantar.pintar(g, this.menu, this.leftPos, this.topPos, x, y);
			ci.cancel();
		}
	}

	/** El juego cuenta con que la ventana esté centrada. */
	@ModifyVariable(method = "mouseClicked", at = @At("STORE"), name = "yo")
	private int calvoscraft$arriba(int y) {
		return Recipiente.lleva(this) ? this.topPos : y;
	}
}
