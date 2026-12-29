package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Obra;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** En el suelo no se junta en un mismo montón lo creado con lo de supervivencia. */
@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
	@Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinMezclar(ItemEntity otro, CallbackInfo ci) {
		if (!Obra.iguales((ItemEntity) (Object) this, otro)) {
			ci.cancel();
		}
	}
}
