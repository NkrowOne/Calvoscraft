package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La lista de intercambios, en su sitio de nuestro marco: el juego cuenta con que la ventana esté centrada. */
@Mixin(MerchantScreen.class)
abstract class MerchantScreenMixin extends AbstractContainerScreen<MerchantMenu> implements Recipiente.Trueques {
	@Shadow
	private int shopItem;
	@Shadow
	private int scrollOff;
	/** Al abrirse, el juego da por elegido el primero, pero no coloca nada hasta que se pulsa uno. */
	@Unique
	private boolean calvoscraft$pulsado;

	private MerchantScreenMixin(MerchantMenu menu, Inventory inventario, Component titulo) {
		super(menu, inventario, titulo);
	}

	@Override
	public int calvoscraft$elegido() {
		return this.calvoscraft$pulsado ? this.shopItem : -1;
	}

	@Override
	public int calvoscraft$primero() {
		return this.scrollOff;
	}

	@Override
	public boolean calvoscraft$encima(int x, int y, int w, int h) {
		Minecraft j = Minecraft.getInstance();
		double a = j.mouseHandler.getScaledXPos(j.getWindow()), b = j.mouseHandler.getScaledYPos(j.getWindow());
		return a >= x && a < x + w && b >= y && b < y + h;
	}

	@Inject(method = "postButtonClick", at = @At("HEAD"))
	private void calvoscraft$elegir(CallbackInfo ci) {
		this.calvoscraft$pulsado = true;
	}

	@ModifyVariable(method = "init", at = @At("STORE"), name = "yo")
	private int calvoscraft$renglones(int y) {
		return Recipiente.lleva(this) ? this.topPos + 8 : y;
	}

	/** Lo que va dentro de cada renglón, un punto más abajo: así queda en el medio. */
	@ModifyVariable(method = {"extractContents", "mouseClicked"}, at = @At("STORE"), name = "yo")
	private int calvoscraft$dentro(int y) {
		return Recipiente.lleva(this) ? this.topPos + 9 : y;
	}

	@ModifyExpressionValue(method = "mouseDragged", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/inventory/MerchantScreen;topPos:I"))
	private int calvoscraft$barra(int y) {
		return Recipiente.lleva(this) ? y + 9 : y;
	}

	/** Sin barra, los renglones son más anchos. */
	@ModifyVariable(method = "extractContents", at = @At("STORE"), name = "xo")
	private int calvoscraft$centrar(int x) {
		return Recipiente.lleva(this) && this.menu.getOffers().size() <= 7 ? x + 3 : x;
	}
}
