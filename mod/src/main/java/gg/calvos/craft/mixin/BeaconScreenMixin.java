package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recipiente;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BeaconScreen.class)
abstract class BeaconScreenMixin extends AbstractContainerScreen<BeaconMenu> implements Recipiente.Poderes {
	@Unique
	private static final List<Item> CALVOSCRAFT$PAGOS = List.of(Items.IRON_INGOT, Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND, Items.NETHERITE_INGOT);
	@Shadow
	private Holder<MobEffect> primary;
	@Shadow
	private Holder<MobEffect> secondary;

	private BeaconScreenMixin(BeaconMenu menu, Inventory inventario, Component titulo) {
		super(menu, inventario, titulo);
	}

	@Override
	public Holder<MobEffect> calvoscraft$principal() {
		return this.primary;
	}

	@Override
	public Holder<MobEffect> calvoscraft$secundario() {
		return this.secondary;
	}

	@Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$rotulos(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		if (Recipiente.lleva(this)) {
			ci.cancel();
		}
	}

	/** Los cinco minerales con los que se paga, del más común al más raro y al lado de su casilla. */
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/item/ItemStack;II)V"))
	private void calvoscraft$pagos(GuiGraphicsExtractor g, ItemStack cual, int x, int y, Operation<Void> original) {
		if (!Recipiente.lleva(this)) {
			original.call(g, cual, x, y);
			return;
		}
		// Algo más pequeños, para que no se toquen.
		g.pose().pushMatrix();
		g.pose().translate(this.leftPos + 53.5F + 15 * CALVOSCRAFT$PAGOS.indexOf(cual.getItem()), this.topPos + 90.5F);
		g.pose().scale(.8125F);
		original.call(g, cual, 0, 0);
		g.pose().popMatrix();
	}
}
