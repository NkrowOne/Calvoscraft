package gg.calvos.craft.mixin;

import gg.calvos.craft.Alivio;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Con el servidor apurado, las criaturas lejanas van a medio ritmo (ver {@link Alivio}). */
@Mixin(ServerLevel.class)
abstract class DescansoMixin {
	@Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$lejosDeTodos(Entity e, CallbackInfo ci) {
		if (Alivio.descansa((ServerLevel) (Object) this, e)) {
			ci.cancel();
		}
	}
}
