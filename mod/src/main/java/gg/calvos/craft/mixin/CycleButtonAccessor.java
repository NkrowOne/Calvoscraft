package gg.calvos.craft.mixin;

import java.util.function.Function;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lo que dice un botón de opciones del juego y cómo pasa de un valor a otro. */
@Mixin(CycleButton.class)
public interface CycleButtonAccessor<T> {
	@Accessor("name")
	Component calvoscraft$nombre();

	@Accessor("valueStringifier")
	Function<T, Component> calvoscraft$texto();

	@Accessor("values")
	CycleButton.ValueListSupplier<T> calvoscraft$valores();

	@Invoker("cycleValue")
	void calvoscraft$pasa(int cuantos);
}
