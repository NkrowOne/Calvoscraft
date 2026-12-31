package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.MapaPropio;
import gg.calvos.craft.cliente.SitioPropio;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.minimap.controls.key.function.AddWaypointFunction;

/** En el servidor, la tecla de guardar un sitio abre nuestra ventana y la de la lista, el mapa. */
@Pseudo
@Mixin(targets = {"xaero.hud.minimap.controls.key.function.AddWaypointFunction", "xaero.hud.minimap.controls.key.function.WaypointMenuFunction"}, remap = false)
abstract class XaeroSitiosMixin {
	@Inject(method = "onPress", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$lasNuestras(CallbackInfo ci) {
		if (!MapaPropio.disponible()) {
			return;
		}
		ci.cancel();
		if ((Object) this instanceof AddWaypointFunction) {
			SitioPropio ventana = SitioPropio.aqui();
			if (ventana != null) {
				Minecraft.getInstance().gui.setScreen(ventana);
			}
		} else {
			MapaPropio.abrir();
		}
	}
}
