package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.MapaPropio;
import gg.calvos.craft.cliente.SitioPropio;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.world.MinimapWorld;

/** Al guardar un sitio que alguien ha compartido en el chat, también sale nuestra ventana. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.waypoint.WaypointSharingHandler", remap = false)
abstract class XaeroCompartidoMixin {
	@WrapOperation(method = "onWaypointAdd", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"), require = 0)
	private void calvoscraft$laNuestra(Gui g, Screen suya, Operation<Void> original, @Local Waypoint punto, @Local(ordinal = 1) MinimapWorld mundo) {
		original.call(g, MapaPropio.disponible() ? SitioPropio.recibido(punto, mundo) : suya);
	}
}
