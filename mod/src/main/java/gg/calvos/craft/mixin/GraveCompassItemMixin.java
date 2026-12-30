package gg.calvos.craft.mixin;

import eu.pb4.graves.registry.GraveCompassItem;
import gg.calvos.craft.juego.MuertesSeguidas;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Con dos tumbas basta una brújula: al recoger la primera, señala la otra. */
@Mixin(GraveCompassItem.class)
abstract class GraveCompassItemMixin {
	@Inject(method = "inventoryTick", at = @At("HEAD"))
	private void calvoscraft$siguiente(ItemStack brujula, ServerLevel nivel, Entity quien, EquipmentSlot hueco, CallbackInfo ci) {
		if (quien instanceof ServerPlayer j) {
			MuertesSeguidas.siguiente(brujula, j);
		}
	}
}
