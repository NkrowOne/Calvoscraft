package gg.calvos.craft.mixin;

import java.util.BitSet;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ToastManager.class)
public interface ToastManagerAccessor {
	/** Los huecos que ocupan ahora los avisos de Minecraft (logros, recetas), de arriba abajo. */
	@Accessor("occupiedSlots")
	BitSet calvoscraft$ocupados();
}
