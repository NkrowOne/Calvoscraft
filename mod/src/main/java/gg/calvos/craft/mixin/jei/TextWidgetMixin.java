package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Contenedores;
import gg.calvos.craft.cliente.Recetario;
import java.util.List;
import mezz.jei.common.gui.elements.TextWidget;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** La experiencia, el tiempo y el coste de las recetas, con la letra de la ventana. */
@Pseudo
@Mixin(value = TextWidget.class, remap = false)
abstract class TextWidgetMixin {
	@ModifyVariable(method = "<init>(Ljava/util/List;IIIILnet/minecraft/client/gui/Font;)V", at = @At("HEAD"), argsOnly = true)
	private static List<FormattedText> calvoscraft$letra(List<FormattedText> texto) {
		return texto.stream().map(Contenedores::conLetra).toList();
	}

	@ModifyArg(method = "drawWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V"), index = 4)
	private int calvoscraft$color(int color) {
		return Recetario.letra(color);
	}
}
