package gg.calvos.craft.mixin;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sin lo que recuerda, Minecraft vuelve a llenar las pestañas del modo creativo y su buscador la próxima vez que se abre. */
@Mixin(CreativeModeTabs.class)
public interface CreativeModeTabsAccessor {
	@Accessor("CACHED_PARAMETERS")
	static void calvoscraft$olvidar(CreativeModeTab.ItemDisplayParameters cuales) {
		throw new AssertionError();
	}
}
