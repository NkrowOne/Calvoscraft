package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un animal traído de fuera no recoge lo creado en la parcela. */
@Mixin(Mob.class)
abstract class MobMixin {
	/** Se comprueba antes de llamar porque varios animales tienen su propia manera de recoger. */
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;pickUpItem(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/item/ItemEntity;)V"))
	private void calvoscraft$delMismoModo(Mob yo, ServerLevel nivel, ItemEntity objeto, Operation<Void> original) {
		if (Obra.iguales(yo, objeto)) {
			original.call(yo, nivel, objeto);
		}
	}
}
