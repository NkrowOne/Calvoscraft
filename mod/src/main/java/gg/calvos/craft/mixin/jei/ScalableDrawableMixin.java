package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import mezz.jei.common.gui.elements.ScalableDrawable;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los paneles y los botones de JEI, dibujados como los nuestros. */
@Pseudo
@Mixin(value = ScalableDrawable.class, remap = false)
abstract class ScalableDrawableMixin {
	@Shadow @Final private Identifier spriteId;

	@Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$pieza(GuiGraphicsExtractor g, int x, int y, int w, int h, CallbackInfo ci) {
		if (this.spriteId.getNamespace().equals("jei") && Recetario.pieza(g, this.spriteId.getPath(), x, y, w, h)) {
			ci.cancel();
		}
	}
}
