package gg.calvos.craft.mixin;

import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EditBox.class)
public interface EditBoxAccessor {
	/** El otro extremo de lo seleccionado. */
	@Accessor("highlightPos")
	int calvoscraft$marcado();
}
