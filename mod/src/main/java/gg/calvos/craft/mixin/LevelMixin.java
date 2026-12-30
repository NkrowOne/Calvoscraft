package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Crecer;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Proteccion;
import gg.calvos.craft.juego.Cruce;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Withers, devastadores y proyectiles tampoco rompen la ciudad, y lo que crece no se sale de su zona. */
@Mixin(Level.class)
abstract class LevelMixin {
	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinSalirse(BlockPos pos, BlockState estado, int opciones, int limite, CallbackInfoReturnable<Boolean> cir) {
		if (Crecer.seSale((Level) (Object) this, pos) || Obra.pisa((Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$intacta(BlockPos pos, boolean soltar, Entity quien, int limite, CallbackInfoReturnable<Boolean> cir) {
		if (quien != null && !Proteccion.puedeRomper(quien, (Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}

	/** Al avisar a los comparadores de al lado, una zona pedida pero aún sin generar cuenta como no cargada: si no, se esperaba por ella. */
	@WrapOperation(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean calvoscraft$sinEsperar(Level nivel, BlockPos pos, Operation<Boolean> pedida) {
		return Cruce.lista(nivel, pos.getX() >> 4, pos.getZ() >> 4, 0) && pedida.call(nivel, pos);
	}
}
