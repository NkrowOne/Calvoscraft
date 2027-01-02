package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** La fila señalada en las listas de Emotecraft, del gris de serie a nuestro azul. */
@Pseudo
@Mixin(targets = {"io.github.kosmx.emotes.arch.gui.animation.HoverFill", "io.github.kosmx.emotes.arch.screen.KeyBindsMenu$BindEntry"}, remap = false)
abstract class FondosGestosMixin {
	@ModifyExpressionValue(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;color(IIII)I"), require = 0)
	private static int calvoscraft$azul(int color) {
		return color == 0x80424242 ? 0x8C3A5A96 : color;
	}
}
