package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Mazmorras;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "com.greymerk.roguelike.treasure.loot.Loot")
abstract class MazmorraTesoroMixin {
	@ModifyVariable(
		method = {
			"setItemName(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;)V",
			"setItemLore(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;)V"
		},
		at = @At("HEAD"), argsOnly = true
	)
	private static String calvoscraft$enEspanol(String texto) {
		return Mazmorras.traducir(texto);
	}
}
