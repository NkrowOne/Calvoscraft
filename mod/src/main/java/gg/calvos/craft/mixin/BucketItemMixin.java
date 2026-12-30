package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un cubo solo se vacía donde quien lo lleva puede construir. */
@Mixin(BucketItem.class)
abstract class BucketItemMixin {
	@Inject(method = "emptyContents", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$dondePuede(LivingEntity quien, Level nivel, BlockPos pos, BlockHitResult golpe, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this == Items.BUCKET) {
			return; // El juego también lo llama con el cubo vacío, que no vierte nada.
		}
		if (!nivel.isClientSide() && quien instanceof Player j && (!Proteccion.puede(j, nivel, pos.getX(), pos.getZ()) || Proteccion.franja(j, pos))) {
			cir.setReturnValue(false);
		}
	}
}
