package gg.calvos.craft.mixin;

import java.nio.file.Path;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solstice no guarda al apagar: se perdían el correo, las casas y los ignorados desde el último guardado automático. */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.data.PlayerDataManager", remap = false)
abstract class SolsticeGuardarMixin {
	@Shadow
	public abstract void saveAll();

	@Inject(method = "setDataPath", at = @At("RETURN"))
	private void calvoscraft$alApagar(Path carpeta, CallbackInfo ci) {
		ServerLifecycleEvents.SERVER_STOPPED.register(servidor -> this.saveAll());
	}
}
