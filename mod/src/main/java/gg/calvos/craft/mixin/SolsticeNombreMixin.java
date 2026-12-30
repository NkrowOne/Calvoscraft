package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.authlib.GameProfile;
import gg.calvos.craft.juego.Nombres;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** El correo muestra el nombre de quien escribe aunque no tenga una cuenta oficial de Minecraft. */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.core.coreModule.CoreModule", remap = false)
abstract class SolsticeNombreMixin {
	@WrapMethod(method = "getUsername")
	private static String calvoscraft$nombre(UUID id, Operation<String> original) {
		return Nombres.perfil(id).map(GameProfile::name).orElse("desconocido");
	}
}
