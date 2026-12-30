package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.UltimaMuerte;
import java.util.List;
import java.util.stream.Stream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.element.render.MinimapElementRenderLocation;
import xaero.hud.minimap.waypoint.render.AbstractWaypointRenderContext;

/**
 * Las marcas de muerte de Xaero se cambian aquí, en lo que va a dibujarse en el mundo y en el minimapa, por la de la brújula (UltimaMuerte).
 * Las guardadas se conservan: en el mapa grande se sigue viendo la última.
 */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.render.AbstractWaypointRenderProvider", remap = false)
abstract class AbstractWaypointRenderProviderMixin {
	@Redirect(
		method = "begin(Lxaero/hud/minimap/element/render/MinimapElementRenderLocation;Lxaero/hud/minimap/waypoint/render/AbstractWaypointRenderContext;)V",
		at = @At(value = "INVOKE", target = "Ljava/util/List;stream()Ljava/util/stream/Stream;"), require = 0
	)
	private Stream<Waypoint> calvoscraft$soloConBrujula(List<Waypoint> marcas, MinimapElementRenderLocation sitio, AbstractWaypointRenderContext contexto) {
		return UltimaMuerte.visibles(marcas, contexto.dimCoordinateScale, sitio == MinimapElementRenderLocation.IN_WORLD);
	}
}
