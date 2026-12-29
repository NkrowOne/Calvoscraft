package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** El mod de los muebles lleva esta palabra escrita en inglés, sin traducción posible. */
@Pseudo
@Mixin(targets = "de.tomalbrc.filament.decoration.DecorationItem")
abstract class DecorationItemMixin {
	@ModifyConstant(method = "appendHoverText", constant = @Constant(stringValue = "§9Dyeable"))
	private String calvoscraft$enEspanol(String original) {
		return "§7Se puede teñir";
	}
}
