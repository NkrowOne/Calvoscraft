package gg.calvos.craft.mixin;

import java.nio.file.Files;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Con cada jugador nuevo, Solstice intentaba copiar un archivo que aún no existe y dejaba un error en el registro. */
@Pseudo
@Mixin(targets = {"me.alexdevs.solstice.data.PlayerData", "me.alexdevs.solstice.data.ServerData"}, remap = false)
abstract class SolsticeCopiaMixin {
	@Shadow(remap = false)
	public abstract Path getDataPath();

	@Inject(method = "backup", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$siExiste(CallbackInfo ci) {
		if (!Files.exists(this.getDataPath())) {
			ci.cancel();
		}
	}
}
