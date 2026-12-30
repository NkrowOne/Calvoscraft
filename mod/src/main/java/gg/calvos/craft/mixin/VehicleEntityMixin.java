package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Al recoger una barca o una vagoneta de supervivencia, lo que lleva dentro sigue siendo de quien la trajo. */
@Mixin(VehicleEntity.class)
abstract class VehicleEntityMixin {
	@WrapMethod(method = "hurtServer")
	private boolean calvoscraft$suyo(ServerLevel nivel, DamageSource fuente, float dano, Operation<Boolean> original) {
		return Obra.golpeado((VehicleEntity) (Object) this, fuente, () -> original.call(nivel, fuente, dano));
	}
}
