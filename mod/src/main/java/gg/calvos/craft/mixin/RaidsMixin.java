package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** En la ciudad no hay invasiones. */
@Mixin(Raids.class)
abstract class RaidsMixin {
	@Inject(method = "createOrExtendRaid", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$enLaCiudadNo(ServerPlayer j, BlockPos pos, CallbackInfoReturnable<Raid> cir) {
		if (Proteccion.ciudad(j.level(), pos.getX(), pos.getZ())) {
			cir.setReturnValue(null);
		}
	}
}
