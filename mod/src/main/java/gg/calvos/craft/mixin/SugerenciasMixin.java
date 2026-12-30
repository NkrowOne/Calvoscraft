package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.CajaDelChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** La lista de comandos que se despliega al escribir: el elegido, sobre azul y en blanco. */
@Mixin(targets = "net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList")
abstract class SugerenciasMixin {
	@Shadow private int offset;
	@Shadow private int current;

	@ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 4), index = 4)
	private int calvoscraft$elegido(int color, @Local(index = 11) int i) {
		return i + this.offset == this.current ? CajaDelChat.ELEGIDO : color;
	}

	@ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = -256))
	private int calvoscraft$letraElegida(int color) {
		return 0xFFFFFFFF;
	}

	@ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = -5592406))
	private int calvoscraft$letra(int color) {
		return CajaDelChat.GRIS;
	}
}
