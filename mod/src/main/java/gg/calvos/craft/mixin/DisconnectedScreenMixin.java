package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gg.calvos.craft.cliente.InicioPropio;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Al perder la conexión con CalvosCraft, se vuelve a entrar desde ahí mismo o se va al menú principal, en vez de a la lista de servidores. */
@Mixin(DisconnectedScreen.class)
abstract class DisconnectedScreenMixin {
	@Shadow
	@Final
	private LinearLayout layout;

	@ModifyExpressionValue(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;allowsMultiplayer()Z"))
	private boolean calvoscraft$volver(boolean aLaLista) {
		AbstractButton otraVez = InicioPropio.otraVez();
		if (otraVez == null) {
			return aLaLista;
		}
		this.layout.addChild(otraVez);
		return false;
	}
}
