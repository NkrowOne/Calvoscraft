package gg.calvos.craft.mixin.jei;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.Efectos;
import gg.calvos.craft.cliente.Recipiente;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.common.gui.GuiProperties;
import mezz.jei.gui.plugins.AbstractContainerScreenHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** La lista de objetos se aparta del marco entero, que sobresale de la ventana de Minecraft, de la mochila y de los efectos. */
@Pseudo
@Mixin(value = AbstractContainerScreenHandler.class, remap = false)
abstract class AbstractContainerScreenHandlerMixin {
	@ModifyReturnValue(method = "apply(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;)Lmezz/jei/api/gui/handlers/IGuiProperties;", at = @At("RETURN"))
	private IGuiProperties calvoscraft$marco(IGuiProperties suyo, @Local(argsOnly = true) AbstractContainerScreen<?> s) {
		int[] m = suyo == null ? null : Recipiente.zona(s);
		if (m == null) {
			return suyo;
		}
		// El marco, sin el punto que se le añade por cada lado: con él, a la lista le falta uno para otra columna.
		int x = Math.max(0, m[0] + 1), y = Math.max(0, m[1]);
		int w = Math.min(s.width, Math.max(m[0] + m[2] - 1, Efectos.derecha(s))) - x, h = Math.min(s.height, m[1] + m[3]) - y;
		return w > 0 && h > 0 ? new GuiProperties(s.getClass(), x, y, w, h, s.width, s.height) : suyo;
	}
}
