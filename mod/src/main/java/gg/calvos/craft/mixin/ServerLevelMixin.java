package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Obra;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lo que nace en una parcela se queda en ella, y llueve menos. */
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

	/** Llueve un tercio menos: entre lluvia y lluvia pasan de 18 000 a 288 000 tics, en lugar de 12 000 a 180 000. La lluvia dura lo mismo. */
	@Unique
	private static final IntProvider calvoscraft$SOL = UniformInt.of(18_000, 288_000);

	@ModifyExpressionValue(method = "advanceWeatherCycle", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ServerLevel;RAIN_DELAY:Lnet/minecraft/util/valueproviders/IntProvider;"))
	private IntProvider calvoscraft$masSol(IntProvider original) {
		return calvoscraft$SOL;
	}
}
