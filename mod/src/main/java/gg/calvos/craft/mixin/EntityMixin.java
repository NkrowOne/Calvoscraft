package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Obra;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lo creado en una parcela tampoco sale de ella por un portal. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@ModifyReturnValue(method = "canUsePortal", at = @At("RETURN"))
	private boolean calvoscraft$sinPortales(boolean puede) {
		return puede && !Obra.creada((Entity) (Object) this);
	}
}
