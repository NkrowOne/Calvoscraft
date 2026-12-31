package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.BaseAtacada;
import gg.calvos.craft.cliente.UltimaMuerte;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.element.render.MinimapElementGraphics;

/** En el minimapa, la calavera de una tumba se dibuja oscura si su color es claro: en blanco no se vería. La base atacada, más grande que las demás marcas. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.render.WaypointMapRenderer", remap = false)
abstract class WaypointMapRendererMixin {
	/** La base atacada, más grande y con un latido, para que se vea entre las demás. */
	@Inject(method = "renderElement(Lxaero/common/minimap/waypoints/Waypoint;ZZDFDDLxaero/hud/minimap/element/render/MinimapElementRenderInfo;Lxaero/hud/minimap/element/render/MinimapElementGraphics;Lxaero/lib/client/graphics/XaeroBufferProvider;)Z", at = @At(value = "INVOKE", target = "Lxaero/hud/minimap/waypoint/render/WaypointMapRenderer;drawIcon(Lxaero/hud/minimap/element/render/MinimapElementGraphics;Lxaero/common/minimap/render/MinimapRendererHelper;Lxaero/common/minimap/waypoints/Waypoint;IIILxaero/lib/client/graphics/XaeroBufferProvider;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"), require = 0)
	private void calvoscraft$baseAtacada(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Waypoint marca, @Local(argsOnly = true) MinimapElementGraphics g) {
		float cuanto = BaseAtacada.Marcas.tamano(marca);
		if (cuanto != 1) {
			g.pose().scale(cuanto, cuanto, 1);
		}
	}

	@ModifyExpressionValue(method = "drawIcon*", at = @At(value = "CONSTANT", args = "floatValue=0.9882F"), require = 0)
	private float calvoscraft$calavera(float blanco, @Local(argsOnly = true) Waypoint marca) {
		return UltimaMuerte.clara(marca) ? 0.09F : blanco;
	}

	/** Su sombra: sobre un color claro se funde con el fondo, porque alrededor de la calavera oscura solo ensucia. */
	@ModifyExpressionValue(method = "drawIcon*", at = @At(value = "CONSTANT", args = "floatValue=0.2431F", ordinal = 0), require = 0)
	private float calvoscraft$rojo(float gris, @Local(argsOnly = true) Waypoint marca) {
		return UltimaMuerte.clara(marca) ? (marca.getWaypointColor().getHex() >> 16 & 255) / 255F : gris;
	}

	@ModifyExpressionValue(method = "drawIcon*", at = @At(value = "CONSTANT", args = "floatValue=0.2431F", ordinal = 1), require = 0)
	private float calvoscraft$verde(float gris, @Local(argsOnly = true) Waypoint marca) {
		return UltimaMuerte.clara(marca) ? (marca.getWaypointColor().getHex() >> 8 & 255) / 255F : gris;
	}

	@ModifyExpressionValue(method = "drawIcon*", at = @At(value = "CONSTANT", args = "floatValue=0.2431F", ordinal = 2), require = 0)
	private float calvoscraft$azul(float gris, @Local(argsOnly = true) Waypoint marca) {
		return UltimaMuerte.clara(marca) ? (marca.getWaypointColor().getHex() >> 0 & 255) / 255F : gris;
	}
}
