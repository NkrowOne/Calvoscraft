package gg.calvos.craft.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Mueve una casilla en la pantalla (Recipiente). Dónde se ve solo lo usa el cliente. */
@Mixin(Slot.class)
public interface SlotAccessor {
	@Mutable
	@Accessor("x")
	void calvoscraft$x(int x);

	@Mutable
	@Accessor("y")
	void calvoscraft$y(int y);
}
