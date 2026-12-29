package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.UltimaMuerte;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.element.render.MinimapElementRenderLocation;
import xaero.hud.minimap.waypoint.render.AbstractWaypointRenderContext;

/**
 * La distancia máxima de los ajustes de Xaero no vale para la última muerte, y para las marcas del jugador no hay que tocarla.
 * Se quita aquí de lo que va a dibujarse en el mundo y en el minimapa: la marca se conserva, y en el mapa grande se sigue viendo.
 */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.render.AbstractWaypointRenderProvider", remap = false)
abstract class AbstractWaypointRenderProviderMixin {
	@Shadow
	@Final
	private List<Waypoint> collectingList;

	@Inject(
		method = "begin(Lxaero/hud/minimap/element/render/MinimapElementRenderLocation;Lxaero/hud/minimap/waypoint/render/AbstractWaypointRenderContext;)V",
		at = @At(value = "INVOKE", target = "Ljava/util/List;stream()Ljava/util/stream/Stream;"), require = 0
	)
	private void calvoscraft$muertesDeCerca(MinimapElementRenderLocation sitio, AbstractWaypointRenderContext contexto, CallbackInfo ci) {
		collectingList.removeIf(marca -> UltimaMuerte.lejos(marca, contexto.dimCoordinateScale));
	}
}
