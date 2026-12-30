package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** El perfil de serie de los mapas de Xaero se guarda como «Default». Solo cambia el nombre que se muestra, no el guardado. */
@Pseudo
@Mixin(targets = {"xaero.lib.common.config.profile.ConfigProfile", "xaero.lib.client.config.sync.profile.SyncedConfigProfileInfo"}, remap = false)
abstract class XaeroPerfilMixin {
	@ModifyReturnValue(method = "getName", at = @At("RETURN"), require = 0)
	private String calvoscraft$porDefecto(String nombre) {
		return "Default".equals(nombre) ? "Por defecto" : nombre;
	}
}
