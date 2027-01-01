package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Personales;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Quien pasa por una parcela no se lleva del suelo nada creado en ella, y nadie se lleva lo que tiene otro dueño. */
@Mixin({ItemEntity.class, ExperienceOrb.class, AbstractArrow.class})
abstract class RecogerMixin {
	@Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$delMismoModo(Player j, CallbackInfo ci) {
		if (!Obra.recoge(j, (Entity) (Object) this) || (Object) this instanceof ItemEntity e && Personales.noEsSuyo(j, e)) {
			ci.cancel();
		}
	}
}
