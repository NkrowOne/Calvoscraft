package gg.calvos.craft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** El nombre de la biblioteca en línea de Emotecraft, que no está en sus traducciones. */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.library.modals.AcceptPrivacyScreen", remap = false)
abstract class BibliotecaGestosMixin {
	@ModifyConstant(method = "<clinit>", constant = @Constant(stringValue = "EmotecraftLibrary"), require = 0)
	private static String calvoscraft$nombre(String nombre) {
		return "Biblioteca de Emotecraft";
	}
}
