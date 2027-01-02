package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.juego.Armas;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlocksAttacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Los escudos de Fausto se gastan con cada golpe que paran, como un arma con cada golpe que da. Uno corriente no nota los de menos de 3 puntos, como los de una araña. */
@Mixin(BlocksAttacks.class)
abstract class EscudoMixin {
	@ModifyExpressionValue(method = "hurtBlockingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/component/BlocksAttacks$ItemDamageFunction;apply(F)I"))
	private int calvoscraft$gasta(int desgaste, @Local(argsOnly = true) ItemStack escudo) {
		return Armas.dueno(escudo) == null ? desgaste : Math.max(1, desgaste);
	}
}
