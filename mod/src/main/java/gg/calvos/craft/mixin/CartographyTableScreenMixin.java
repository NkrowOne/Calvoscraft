package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.cliente.Recipiente;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CartographyTableScreen.class)
abstract class CartographyTableScreenMixin extends AbstractContainerScreen<CartographyTableMenu> {
	private CartographyTableScreenMixin(CartographyTableMenu menu, Inventory inventario, Component titulo) {
		super(menu, inventario, titulo);
	}

	/** La muestra enseña lo que va a salir. Si no sale nada, el mapa tal como está: Minecraft enseñaba dos copias de un mapa vacío. */
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/CartographyTableScreen;extractResultingMap(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/level/saveddata/maps/MapId;Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;ZZZZ)V"))
	private void calvoscraft$muestra(CartographyTableScreen yo, GuiGraphicsExtractor g, MapId cual, MapItemSavedData mapa, boolean copia, boolean amplia, boolean bloquea, boolean fallo, Operation<Void> original) {
		boolean sale = !Recipiente.lleva(this) || this.menu.getSlot(2).hasItem();
		original.call(yo, g, cual, mapa, copia && sale, amplia && sale, bloquea && sale, fallo);
	}
}
