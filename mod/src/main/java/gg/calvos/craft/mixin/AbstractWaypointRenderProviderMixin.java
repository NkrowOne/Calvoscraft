package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.BaseAtacada;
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
 * Se suma la base que le estén atacando (BaseAtacada).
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

	/** Ya ordenadas: la última se dibuja encima de las demás. */
	@ModifyExpressionValue(
		method = "begin(Lxaero/hud/minimap/element/render/MinimapElementRenderLocation;Lxaero/hud/minimap/waypoint/render/AbstractWaypointRenderContext;)V",
		at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;sorted()Ljava/util/stream/Stream;"), require = 0
	)
	private Stream<Waypoint> calvoscraft$baseAtacada(Stream<Waypoint> marcas, @Local(argsOnly = true) MinimapElementRenderLocation sitio) {
		return Stream.concat(marcas.filter(m -> !BaseAtacada.Marcas.tapada(m)), BaseAtacada.Marcas.visibles(sitio == MinimapElementRenderLocation.IN_WORLD));
	}
}
