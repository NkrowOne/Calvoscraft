package gg.calvos.craft.mixin;

import eu.pb4.sgui.api.gui.SimpleGui;
import gg.calvos.craft.juego.VentanasDeMods;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La olla dice qué plato sale de lo que hay dentro: el modpack no tiene sus recetas y lo escribe en la cabecera de la ventana (cliente/Estacion.java). */
@Pseudo
@Mixin(targets = "eu.pb4.farmersdelightpatch.impl.ui.CookingPotUi", remap = false)
abstract class OllaMixin {
	@Unique
	private List<Item> calvoscraft$dentro;
	@Unique
	private Component calvoscraft$plato;

	@Inject(method = "updateState", at = @At("RETURN"))
	private void calvoscraft$queSale(CallbackInfo ci) {
		SimpleGui olla = (SimpleGui) (Object) this;
		List<Item> dentro = VentanasDeMods.ingredientes(olla);
		if (!dentro.equals(this.calvoscraft$dentro)) {
			this.calvoscraft$dentro = dentro;
			this.calvoscraft$plato = VentanasDeMods.plato(olla.getPlayer().level(), dentro);
		}
		if (this.calvoscraft$plato != null) {
			ItemStack flecha = olla.getGuiElement(VentanasDeMods.COCIENDO).getItemStack().copy();
			flecha.set(DataComponents.CUSTOM_NAME, this.calvoscraft$plato);
			flecha.remove(DataComponents.TOOLTIP_DISPLAY);
			olla.setSlot(VentanasDeMods.COCIENDO, flecha);
		}
	}
}
