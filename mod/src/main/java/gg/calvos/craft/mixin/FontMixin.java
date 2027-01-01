package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Piel;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** En las pantallas con nuestra letra, los textos también se miden con ella: así siguen centrados. */
@Mixin(Font.class)
abstract class FontMixin {
	@ModifyVariable(method = "getGlyphSource", at = @At("HEAD"), argsOnly = true)
	private FontDescription calvoscraft$letra(FontDescription cual) {
		return Piel.mide((Font) (Object) this, cual);
	}
}
