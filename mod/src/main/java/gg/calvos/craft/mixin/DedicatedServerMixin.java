package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.ciudad.Obras;
import net.minecraft.server.dedicated.DedicatedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Con la ciudad en obras, el servidor no se detiene por estar vacío: es cuando mejor avanzan. */
@Mixin(value = DedicatedServer.class, remap = false)
abstract class DedicatedServerMixin {
	@ModifyReturnValue(method = "pauseWhenEmptySeconds", at = @At("RETURN"))
	private int calvoscraft$conObrasNo(int segundos) {
		return Obras.enMarcha() ? 0 : segundos;
	}
}
