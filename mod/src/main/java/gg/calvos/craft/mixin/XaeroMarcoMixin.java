package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.Marcador;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import xaero.common.HudMod;
import xaero.common.minimap.render.MinimapRenderer;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;

/** El marco del minimapa, con el borde de nuestras ventanas. Quien elige otro en las opciones de Xaero tiene el que ha elegido. */
@Pseudo
@Mixin(value = MinimapRenderer.class, remap = false)
abstract class XaeroMarcoMixin {
	@ModifyExpressionValue(method = "renderMinimap", at = @At(value = "FIELD", target = "Lxaero/hud/render/TextureLocations;MINIMAP_FRAME_TEXTURES:Lnet/minecraft/resources/Identifier;"), require = 0)
	private Identifier calvoscraft$marco(Identifier suyo) {
		return (Integer) HudMod.INSTANCE.getHudConfigs().getClientConfigManager().getEffective(MinimapProfiledConfigOptions.FRAME) == 0 ? Marcador.MARCO_DEL_MAPA : suyo;
	}
}
