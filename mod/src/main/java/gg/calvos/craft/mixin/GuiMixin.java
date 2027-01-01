package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.PausaPropia;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** El menú de Escape, con nuestro diseño (cliente/PausaPropia.java). */
@Mixin(Gui.class)
abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen calvoscraft$nuestra(Screen s) {
		return PausaPropia.cambiar(s);
	}
}
