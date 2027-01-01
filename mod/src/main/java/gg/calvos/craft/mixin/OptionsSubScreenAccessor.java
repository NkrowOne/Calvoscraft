package gg.calvos.craft.mixin;

import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Una página de opciones del juego: sus opciones y desde dónde se abrió. */
@Mixin(OptionsSubScreen.class)
public interface OptionsSubScreenAccessor {
	@Accessor("list")
	OptionsList calvoscraft$lista();

	@Accessor("lastScreen")
	Screen calvoscraft$anterior();
}
