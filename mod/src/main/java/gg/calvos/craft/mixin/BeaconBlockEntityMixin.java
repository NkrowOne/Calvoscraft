package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Obra;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los faros de las parcelas solo dan luz: su fuerza llegaría al otro lado de la muralla. */
@Mixin(BeaconBlockEntity.class)
abstract class BeaconBlockEntityMixin {
	@Inject(method = "applyEffects", at = @At("HEAD"), cancellable = true)
	private static void calvoscraft$soloLuz(Level nivel, BlockPos pos, int pisos, Holder<MobEffect> uno, Holder<MobEffect> otro, CallbackInfo ci) {
		if (Obra.parcela(nivel, pos)) {
			ci.cancel();
		}
	}
}
