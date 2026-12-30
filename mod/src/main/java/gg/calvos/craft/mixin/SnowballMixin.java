package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Juegos;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los tomates de la grada y la pintura en los Juegos del Calvo. */
@Mixin(Snowball.class)
abstract class SnowballMixin {
	@Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$tomatazo(EntityHitResult golpe, CallbackInfo ci) {
		if (Juegos.tomatazo((Snowball) (Object) this, golpe.getEntity())) {
			ci.cancel();
		}
	}

	@Inject(method = "onHit", at = @At("HEAD"))
	private void calvoscraft$salpicar(HitResult golpe, CallbackInfo ci) {
		if (golpe.getType() == HitResult.Type.BLOCK) {
			Juegos.salpicar((Snowball) (Object) this, golpe.getLocation());
		}
	}
}
