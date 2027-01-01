package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Marcador;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.HudMod;
import xaero.common.minimap.render.MinimapRenderer;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.compass.render.CardinalDirection;
import xaero.hud.minimap.config.util.MinimapConfigClientUtils;
import xaero.hud.minimap.module.MinimapSession;

/** El norte, el sur, el este y el oeste del minimapa, con nuestra letra. Quien los cambia de sitio o de tamaño en las opciones de Xaero tiene los suyos. */
@Pseudo
@Mixin(value = MinimapRenderer.class, remap = false)
abstract class XaeroBrujulaMixin {
	@Shadow
	public abstract double getRenderAngle(boolean norteFijo);

	@Unique
	private static boolean calvoscraft$nuestra() {
		var c = HudMod.INSTANCE.getHudConfigs().getClientConfigManager();
		return Marcador.conBrujula() && (Integer) c.getEffective(MinimapProfiledConfigOptions.COMPASS_LOCATION) == 1 && (Integer) c.getEffective(MinimapProfiledConfigOptions.COMPASS_SCALE) <= 0;
	}

	@Inject(method = "renderCompass", at = @At("HEAD"), cancellable = true, require = 0)
	private void calvoscraft$sinLaSuya(CallbackInfo ci) {
		if (calvoscraft$nuestra()) {
			ci.cancel();
		}
	}

	@Inject(method = "renderOutsidePip", at = @At("TAIL"), require = 0)
	private void calvoscraft$brujula(MinimapSession sesion, int x, int y, int ancho, int alto, double escala, float suEscala, int lado, float parcial, GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!calvoscraft$nuestra()) {
			return;
		}
		int mapa = sesion.getProcessor().getMinimapSize(), forma = (Integer) HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.SHAPE);
		float w = sesion.getWidth(escala);
		double giro = this.getRenderAngle(MinimapConfigClientUtils.getEffectiveNorthLocked(mapa / 2, forma));
		CardinalDirection[] d = CardinalDirection.values();
		String[] letras = new String[d.length];
		for (int i = 0; i < d.length; i++) {
			letras[i] = d[i].getInitials().getString();
		}
		Marcador.brujula(g, x + w / 2, y + w / 2, mapa / 4F * w / sesion.getConfiguredWidth(), Math.toRadians(giro), forma == 1, letras);
	}
}
