package gg.calvos.craft.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("leftPos")
	int calvoscraft$izquierda();

	@Accessor("topPos")
	int calvoscraft$arriba();

	@Accessor("imageWidth")
	int calvoscraft$ancho();

	@Accessor("hoveredSlot")
	Slot calvoscraft$senalado();
}
