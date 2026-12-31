package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Armas;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MaceItem.class)
abstract class MaceItemMixin {
	/** El daño por caída de la maza exclusiva no cuenta contra jugadores: se vende por monedas y las demás no. */
	@ModifyReturnValue(method = "getAttackDamageBonus", at = @At("RETURN"))
	private float calvoscraft$sinVentaja(float mas, Entity victima, float dano, DamageSource fuente) {
		ItemStack i = fuente.getWeaponItem();
		return victima instanceof Player && i != null && Armas.dueno(i) != null ? 0 : mas;
	}
}
