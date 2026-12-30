package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El martillo gira bloques también con el clic izquierdo: solo donde se puede construir. */
@Pseudo
@Mixin(targets = "eu.pb4.polydecorations.item.HammerItem")
abstract class MartilloMixin {
	@Inject(method = "apply", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$conPermiso(Player j, Level nivel, BlockPos pos, Vec3 punto, boolean alReves, CallbackInfoReturnable<Boolean> cir) {
		if (!nivel.isClientSide() && !Proteccion.puedeTocar(j, pos)) {
			cir.setReturnValue(false);
		}
	}
}
