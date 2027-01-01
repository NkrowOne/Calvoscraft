package gg.calvos.craft.mixin;

import eu.pb4.polymer.core.impl.ui.CreativeTabListUi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** La ventana que abre /muebles trae su título en inglés y sin traducción. */
@Mixin(value = CreativeTabListUi.class, remap = false)
abstract class CreativeTabListUiMixin {
	@ModifyConstant(method = "<init>", constant = @Constant(stringValue = "Creative Item Groups"), require = 0)
	private static String calvoscraft$enEspanol(String ingles) {
		return "Muebles y bloques";
	}
}
