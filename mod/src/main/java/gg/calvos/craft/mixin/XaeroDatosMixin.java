package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.TextosFijos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** El nombre de la dimensión que se puede mostrar bajo el minimapa de Xaero. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.info.render.compile.InfoDisplayCompiler", remap = false)
abstract class XaeroDatosMixin {
	@ModifyVariable(method = "addLine(Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true, require = 0)
	private String calvoscraft$dimension(String linea) {
		return TextosFijos.dimension(linea);
	}
}
