package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Proteccion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** De los huevos lanzados en la ciudad solo nacen pollos si son de esa misma parcela. */
@Mixin(ThrownEgg.class)
abstract class ThrownEggMixin {
	@WrapOperation(method = "onHit", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean calvoscraft$sinPollos(Level nivel, Entity pollo, Operation<Boolean> original) {
		Entity huevo = (Entity) (Object) this;
		return (!Proteccion.ciudad(huevo) || Obra.enCasa(huevo)) && original.call(nivel, pollo);
	}
}
