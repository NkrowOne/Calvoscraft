package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Proteccion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La experiencia creada en una parcela no se junta con la de supervivencia. */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
	@Inject(method = "tryMergeToExisting", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$aparte(ServerLevel nivel, Vec3 donde, int valor, CallbackInfoReturnable<Boolean> cir) {
		if (Proteccion.ciudad(nivel, Mth.floor(donde.x), Mth.floor(donde.z))) {
			cir.setReturnValue(false);
		}
	}

	@ModifyReturnValue(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;)Z", at = @At("RETURN"))
	private boolean calvoscraft$sinMezclar(boolean puede, ExperienceOrb otra) {
		return puede && Obra.iguales((ExperienceOrb) (Object) this, otra);
	}
}
