package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lo que nace en una parcela se queda en ella. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$nace(Entity e, CallbackInfoReturnable<Boolean> cir) {
		if (!Obra.nace((ServerLevel) (Object) this, e)) {
			cir.setReturnValue(false);
		}
	}

	@WrapMethod(method = "tickNonPassenger")
	private void calvoscraft$actua(Entity e, Operation<Void> original) {
		Obra.mover(e, () -> original.call(e));
	}

	@WrapMethod(method = "tickPassenger")
	private void calvoscraft$actuaPasajero(Entity vehiculo, Entity e, Operation<Void> original) {
		Obra.mover(e, () -> original.call(vehiculo, e));
	}

	/** Fantasmas, patrullas y gatos tampoco aparecen dentro de la muralla; el vendedor ambulante, sí. */
	@WrapMethod(method = "tickCustomSpawners")
	private void calvoscraft$visitas(boolean enemigos, Operation<Void> original) {
		Obra.visitas(() -> original.call(enemigos));
	}

	@Inject(method = "tickNonPassenger", at = @At("RETURN"))
	private void calvoscraft$vigilar(Entity e, CallbackInfo ci) {
		Obra.vigilar(e);
	}

	@Inject(method = "tickPassenger", at = @At("RETURN"))
	private void calvoscraft$vigilarPasajero(Entity vehiculo, Entity e, CallbackInfo ci) {
		Obra.vigilar(e);
	}
}
