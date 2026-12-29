package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Flechas con fuego que encienden la dinamita, las velas o las hogueras de otro. */
@Mixin(Projectile.class)
abstract class ProjectileMixin {
	@Inject(method = "mayInteract", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$enSuZona(ServerLevel nivel, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (!Proteccion.puedeRomper((Projectile) (Object) this, nivel, pos)) {
			cir.setReturnValue(false);
		}
	}
}
