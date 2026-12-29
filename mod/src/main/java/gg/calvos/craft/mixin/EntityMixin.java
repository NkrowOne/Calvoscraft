package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Obra;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lo creado en una parcela tampoco sale de ella por un portal. */
@Mixin(Entity.class)
abstract class EntityMixin {
	/** Ni deja nada en el suelo. */
	@Inject(
		method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
		at = @At("HEAD"), cancellable = true
	)
	private void calvoscraft$sinSoltar(CallbackInfoReturnable<ItemEntity> cir) {
		if (Obra.sueltaNada((Entity) (Object) this)) {
			cir.setReturnValue(null);
		}
	}

	@ModifyReturnValue(method = "canUsePortal", at = @At("RETURN"))
	private boolean calvoscraft$sinPortales(boolean puede) {
		return puede && !Obra.creada((Entity) (Object) this);
	}
}
