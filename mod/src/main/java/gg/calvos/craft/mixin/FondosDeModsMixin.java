package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.VentanasDeMods;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La olla, las estanterías, el buzón y el cubo de basura, con el aspecto de los demás menús. */
@Pseudo
@Mixin(targets = {"eu.pb4.polydecorations.ui.UiResourceCreator", "eu.pb4.farmersdelightpatch.impl.res.UiResourceCreator"}, remap = false)
abstract class FondosDeModsMixin {
	@Inject(method = "background", at = @At("RETURN"), cancellable = true)
	private static void calvoscraft$nuestro(String cual, CallbackInfoReturnable<Function<Component, Component>> cir) {
		cir.setReturnValue(VentanasDeMods.fondo(cual, cir.getReturnValue()));
	}
}
