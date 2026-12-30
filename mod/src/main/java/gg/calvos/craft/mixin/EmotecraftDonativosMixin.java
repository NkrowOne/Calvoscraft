package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** En los ajustes de los gestos se deja el título normal, sin los enlaces para donar. Siguen en la ficha del mod, en la lista de mods. */
@Pseudo
@Mixin(targets = "io.github.kosmx.emotes.arch.gui.screen.ConfigScreen", remap = false)
abstract class EmotecraftDonativosMixin {
	@ModifyExpressionValue(method = "addTitle", at = @At(value = "INVOKE", target = "Ljava/lang/String;equals(Ljava/lang/Object;)Z"), require = 0)
	private boolean calvoscraft$tituloNormal(boolean conEnlaces) {
		return false;
	}
}
