package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Withers, devastadores y proyectiles tampoco rompen la ciudad. */
@Mixin(Level.class)
abstract class LevelMixin {
	@Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$intacta(BlockPos pos, boolean soltar, Entity quien, int limite, CallbackInfoReturnable<Boolean> cir) {
		if (quien != null && !Proteccion.puedeRomper(quien, (Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}
}
