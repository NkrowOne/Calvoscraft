package gg.calvos.craft.mixin;

import eu.pb4.polymer.virtualentity.api.elements.DisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import gg.calvos.craft.ciudad.Nombres;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Cada pieza de un bloque lleva el nombre del bloque. */
@Mixin(value = ItemDisplayElement.class, remap = false)
abstract class ItemDisplayElementMixin extends DisplayElement {
	/** La última pieza sin nombre y su copia con él: si vuelve la misma, se devuelve la misma copia, porque una nueva se enviaría otra vez a todos. */
	@Unique
	private ItemStack calvoscraft$sin, calvoscraft$con;

	@ModifyVariable(method = "setItem", at = @At("HEAD"), argsOnly = true)
	private ItemStack calvoscraft$conNombre(ItemStack pieza) {
		if (this.calvoscraft$con != null && pieza == this.calvoscraft$sin) {
			return this.calvoscraft$con;
		}
		ItemStack con = Nombres.poner(pieza, this.getHolder());
		if (con != pieza) {
			this.calvoscraft$sin = pieza;
			this.calvoscraft$con = con;
		}
		return con;
	}
}
