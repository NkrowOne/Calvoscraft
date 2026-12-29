package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un animal traído de fuera no recoge lo creado en la parcela. */
@Mixin(Mob.class)
abstract class MobMixin {
	@Inject(method = "pickUpItem", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$delMismoModo(ServerLevel nivel, ItemEntity objeto, CallbackInfo ci) {
		if (!Obra.iguales((Mob) (Object) this, objeto)) {
			ci.cancel();
		}
	}
}
