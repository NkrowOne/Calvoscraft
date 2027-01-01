package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.cliente.Libro;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.GhostSlots;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Lo que falta para la receta elegida en el libro, con la forma de nuestras casillas. */
@Mixin(GhostSlots.class)
abstract class GhostSlotsMixin implements Libro.Marcas {
	/** El velo que pone el juego delante del objeto; lo demás va detrás. */
	@Unique
	private static final int calvoscraft$VELO = 0x30FFFFFF;

	@Shadow
	@Final
	private Reference2ObjectMap<Slot, ?> ingredients;

	@Override
	public boolean calvoscraft$hay() {
		return !this.ingredients.isEmpty();
	}

	@WrapOperation(method = "lambda$extractRenderState$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
	private void calvoscraft$marca(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> suyo, @Local(argsOnly = true) Slot s) {
		if (!Libro.falta(g, s, color == calvoscraft$VELO)) {
			suyo.call(g, x0, y0, x1, y1, color);
		}
	}
}
