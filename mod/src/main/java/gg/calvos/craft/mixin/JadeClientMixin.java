package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.MenusPropios;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Jade escribe de qué mod es cada objeto. En los menús del servidor los objetos son botones: salía «Minecraft» encima, también en los que no llevan descripción. */
@Pseudo
@Mixin(targets = "snownee.jade.JadeClient", remap = false)
abstract class JadeClientMixin {
	@Inject(method = "appendModName", at = @At("HEAD"), cancellable = true, require = 0)
	private static void calvoscraft$sinNombreDelMod(ItemStack objeto, CallbackInfoReturnable<Component> cir) {
		if (MenusPropios.es(Minecraft.getInstance().gui.screen())) {
			cir.setReturnValue(null);
		}
	}
}
