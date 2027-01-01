package gg.calvos.craft.mixin;

import java.util.Optional;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.Holder;
import net.minecraft.server.dialog.Dialog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lo que el servidor añade al menú de Escape: sus enlaces, si los tiene. */
@Mixin(PauseScreen.class)
public interface PauseScreenInvoker {
	@Invoker("getCustomAdditions")
	Optional<? extends Holder<Dialog>> calvoscraft$anadidos();
}
