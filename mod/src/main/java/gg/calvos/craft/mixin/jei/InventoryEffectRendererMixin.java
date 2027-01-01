package gg.calvos.craft.mixin.jei;

import gg.calvos.craft.cliente.Efectos;
import gg.calvos.craft.cliente.Recipiente;
import java.util.List;
import mezz.jei.common.gui.InventoryEffectRenderer;
import mezz.jei.common.util.ImmutableRect2i;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = InventoryEffectRenderer.class, remap = false)
abstract class InventoryEffectRendererMixin {
	/** La lista de objetos deja sitio a los efectos donde están ahora. */
	@Inject(method = "getEffectAreas", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$tarjetas(AbstractContainerScreen<?> s, boolean estrechas, CallbackInfoReturnable<List<ImmutableRect2i>> ci) {
		if (Recipiente.lleva(s)) {
			ci.setReturnValue(!s.showsActiveEffects() ? List.of() : Efectos.zonas(s, estrechas).stream().map(m -> new ImmutableRect2i(m[0], m[1], m[2], m[3])).toList());
		}
	}
}
