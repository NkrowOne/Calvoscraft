package gg.calvos.craft.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Permite escribir los carteles de las parcelas mientras se genera el mundo, cuando el bloque aún no tiene nivel. */
@Mixin(SignBlockEntity.class)
abstract class SignBlockEntityMixin {
	@Inject(method = "markUpdated", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinNivel(CallbackInfo ci) {
		if (((BlockEntity) (Object) this).getLevel() == null) {
			ci.cancel();
		}
	}
}
