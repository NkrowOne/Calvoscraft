package gg.calvos.craft.mixin;

import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TitleScreen.class)
public interface TitleScreenAccessor {
	@Accessor("realmsNotificationsScreen")
	void calvoscraft$setRealmsNotificationsScreen(RealmsNotificationsScreen avisos);
}
