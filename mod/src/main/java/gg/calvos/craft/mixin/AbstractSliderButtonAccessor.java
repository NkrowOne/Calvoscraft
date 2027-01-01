package gg.calvos.craft.mixin;

import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** El tirador de una barra del juego, de 0 a 1. */
@Mixin(AbstractSliderButton.class)
public interface AbstractSliderButtonAccessor {
	@Accessor("value")
	double calvoscraft$lee();

	@Accessor("canChangeValue")
	void calvoscraft$conTeclas(boolean si);

	@Invoker("setValue")
	void calvoscraft$pon(double v);
}
