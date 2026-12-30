package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Los mapas de Xaero escriben «(unset)» junto a los botones que no tienen tecla. */
@Pseudo
@Mixin(targets = "xaero.lib.client.controls.util.KeyMappingUtils", remap = false)
abstract class XaeroTeclaMixin {
	@ModifyReturnValue(method = "getKeyName", at = @At("RETURN"), require = 0)
	private static String calvoscraft$sinTecla(String tecla) {
		return "(unset)".equals(tecla) ? "(sin tecla)" : tecla;
	}
}
