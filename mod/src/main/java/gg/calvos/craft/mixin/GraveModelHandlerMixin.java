package gg.calvos.craft.mixin;

import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.model.GraveModelHandler;
import eu.pb4.graves.model.ModelDataProvider;
import gg.calvos.craft.ciudad.Nombres;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** La lápida dice de quién es, igual que su cartel. */
@Mixin(value = GraveModelHandler.class, remap = false)
abstract class GraveModelHandlerMixin implements Nombres.Propio {
	@Shadow
	private ModelDataProvider dataPrivider;

	@Override
	public Component calvoscraft$nombre() {
		var perfil = this.dataPrivider == null ? null : this.dataPrivider.getGraveGameProfile();
		// Sin dueño conocido, el mod de tumbas pone uno inventado.
		return Component.literal(perfil == null || perfil.equals(Grave.DEFAULT_PROFILE_COMPONENT) ? "Tumba" : perfil.name().map(n -> "Tumba de " + n).orElse("Tumba"));
	}
}
