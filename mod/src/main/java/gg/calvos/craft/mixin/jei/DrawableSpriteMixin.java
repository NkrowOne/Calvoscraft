package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Recetario;
import java.util.function.Supplier;
import mezz.jei.common.gui.elements.DrawableSprite;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las casillas, las flechas, las llamas y las pestañas de JEI, iguales que las de las demás ventanas. */
@Pseudo
@Mixin(value = DrawableSprite.class, remap = false)
abstract class DrawableSpriteMixin {
	@Shadow @Final private Supplier<TextureAtlasSprite> spriteSupplier;
	@Shadow @Final private int width;
	@Shadow @Final private int height;

	@Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIII)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dibujo(GuiGraphicsExtractor g, int x, int y, int arriba, int abajo, int izquierda, int derecha, CallbackInfo ci) {
		Identifier cual = this.spriteSupplier.get().contents().name();
		if (this.width > 0 && cual.getNamespace().equals("jei") && Recetario.dibujo(g, cual.getPath(), x, y, this.width, this.height, arriba, abajo, izquierda, derecha)) {
			ci.cancel();
		}
	}
}
