package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.Terreno;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/** Un horno, una tolva o una cámara del tesoro junto a terreno a medio crear no esperan a que se termine. */
@Mixin(Level.class)
abstract class SinCrearBloquesMixin {
	@WrapMethod(method = "tickBlockEntities")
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
