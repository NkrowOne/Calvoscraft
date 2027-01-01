package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Propio;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El yunque encanta y cambia el nombre de las armas especiales, pero no las repara. */
@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin extends ItemCombinerMenu {
	@Shadow
	@Final
	private DataSlot cost;
	@Unique
	private boolean calvoscraft$avisado;

	private AnvilMenuMixin(MenuType<?> tipo, int id, Inventory inventario, ContainerLevelAccess donde, ItemCombinerMenuSlotDefinition huecos) {
		super(tipo, id, inventario, donde, huecos);
	}

	@Inject(method = "createResult", at = @At("RETURN"))
	private void calvoscraft$enElTaller(CallbackInfo ci) {
		ItemStack antes = this.resultSlots.getItem(0), sale = Propio.yunque(this.inputSlots.getItem(0), this.inputSlots.getItem(1), antes);
		if (sale != antes) {
			this.resultSlots.setItem(0, sale);
			if (sale.isEmpty()) {
				this.cost.set(0);
				if (!this.calvoscraft$avisado) {
					this.calvoscraft$avisado = true;
					Propio.soloEnElTaller(this.player, this.inputSlots.getItem(1));
				}
			}
			this.broadcastChanges();
		}
	}
}
