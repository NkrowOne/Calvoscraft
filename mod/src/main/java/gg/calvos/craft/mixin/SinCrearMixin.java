package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.Terreno;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;

/** Una criatura que busca cama, trabajo o camino no espera a que se cree el terreno: un aldeano llegó a detener el servidor 5 s. */
@Mixin(Mob.class)
abstract class SinCrearMixin {
	@WrapMethod(method = "serverAiStep")
	private void calvoscraft$sinCrear(Operation<Void> seguir) {
		boolean antes = Terreno.sinCrear;
		Terreno.sinCrear = true;
		try {
			seguir.call();
		} finally {
			Terreno.sinCrear = antes;
		}
	}
}
