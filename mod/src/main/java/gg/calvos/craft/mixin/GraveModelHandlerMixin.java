package gg.calvos.craft.mixin;

import com.mojang.datafixers.util.Pair;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.model.GraveModelHandler;
import eu.pb4.graves.model.ModelDataProvider;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import gg.calvos.craft.ciudad.Nombres;
import gg.calvos.craft.ciudad.TumbaBedrock;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La lápida dice de quién es, igual que su cartel. */
@Mixin(value = GraveModelHandler.class, remap = false)
abstract class GraveModelHandlerMixin implements Nombres.Propio {
	@Shadow
	private ModelDataProvider dataPrivider;
	@Shadow
	private float yaw;
	@Shadow
	@Final
	private List<Pair<ItemDisplayElement, ?>> itemDisplays;

	/** El mod quita y vuelve a poner todas las piezas cuando cambia algo. */
	@Inject(method = "updateModel", at = @At("RETURN"))
	private void calvoscraft$enBedrock(CallbackInfo c) {
		if (this.dataPrivider != null) {
			TumbaBedrock.poner((ElementHolder) (Object) this, this.yaw, this.dataPrivider.getGraveGameProfile(), this.dataPrivider.isGraveProtected(), this.itemDisplays.stream().map(p -> p.getFirst().getItem()).toList());
		}
	}

	@Override
	public Component calvoscraft$nombre() {
		var perfil = this.dataPrivider == null ? null : this.dataPrivider.getGraveGameProfile();
		// Sin dueño conocido, el mod de tumbas pone uno inventado.
		return Component.literal(perfil == null || perfil.equals(Grave.DEFAULT_PROFILE_COMPONENT) ? "Tumba" : perfil.name().map(n -> "Tumba de " + n).orElse("Tumba"));
	}
}
