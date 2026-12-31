package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.cliente.GuiaMapa;
import gg.calvos.craft.cliente.Rumbo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import xaero.hud.minimap.Minimap;
import xaero.hud.minimap.module.MinimapSession;

/** La franja del destino va pegada al minimapa; las coordenadas y los demás datos de Xaero, a continuación. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.info.render.InfoDisplayRenderer", remap = false)
abstract class XaeroGuiaMixin {
	@WrapMethod(method = "render", require = 0)
	private void calvoscraft$guia(MinimapSession sesion, Minimap mapa, int alto, int lado, BlockPos donde, int x, int y, float escala, GuiGraphicsExtractor g, Operation<Void> original) {
		GuiaMapa.dibujar(g, x, y, lado, escala);
		original.call(sesion, mapa, alto, lado, donde, x, y + Rumbo.junto(g, x, y, lado, alto, escala), escala, g);
	}
}
