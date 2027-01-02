package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.AmigosEnElMapa;
import gg.calvos.craft.cliente.UltimaMuerte;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.minimap.element.render.MinimapElementRenderInfo;
import xaero.hud.minimap.element.render.MinimapElementRenderLocation;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElement;

/** Los amigos lejanos, sobre el mundo, también van más pequeños y tenues, salvo aquel hasta el que guía el mapa. En el minimapa, como siempre. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElementRenderer", remap = false)
abstract class XaeroAmigosMixin {
	@Unique
	private static final String DIBUJAR = "renderElement(Lxaero/hud/minimap/player/tracker/PlayerTrackerMinimapElement;ZZDFDDLxaero/hud/minimap/element/render/MinimapElementRenderInfo;Lxaero/hud/minimap/element/render/MinimapElementGraphics;Lxaero/lib/client/graphics/XaeroBufferProvider;)Z";
	@Unique
	private UltimaMuerte.Aspecto calvoscraft$aspecto = UltimaMuerte.Aspecto.ENTERA;

	@Inject(method = DIBUJAR, at = @At("HEAD"), require = 0)
	private void calvoscraft$lejos(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) PlayerTrackerMinimapElement<?> amigo, @Local(argsOnly = true, ordinal = 0) boolean mirado, @Local(argsOnly = true) MinimapElementRenderInfo info) {
		this.calvoscraft$aspecto = info.location != MinimapElementRenderLocation.IN_WORLD || AmigosEnElMapa.esGuiado(amigo.getPlayerId()) ? UltimaMuerte.Aspecto.ENTERA
			: UltimaMuerte.amigo(Math.hypot(amigo.getX() - info.renderEntityPos.x, amigo.getZ() - info.renderEntityPos.z), mirado);
	}

	@ModifyExpressionValue(method = DIBUJAR, at = @At(value = "FIELD", target = "Lxaero/hud/minimap/player/tracker/PlayerTrackerMinimapElementRenderContext;iconScale:F"), require = 0)
	private float calvoscraft$tamano(float escala) {
		return escala * this.calvoscraft$aspecto.tamano();
	}

	/** La opacidad de quien sale sobre el mundo sin que se le mire. */
	@ModifyExpressionValue(method = DIBUJAR, at = @At(value = "CONSTANT", args = "floatValue=0.5F"), require = 0)
	private float calvoscraft$tenue(float opacidad) {
		return opacidad * this.calvoscraft$aspecto.opacidad();
	}
}
