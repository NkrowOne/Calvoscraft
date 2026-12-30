package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cuadros, marcos, soportes de armadura, vagonetas y cristales: tampoco se rompen a flechazos. La orden /kill sí puede con ellos. */
@Mixin({BlockAttachedEntity.class, ItemFrame.class, ArmorStand.class, VehicleEntity.class, EndCrystal.class})
abstract class BlockAttachedEntityMixin {
	@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$protegido(ServerLevel nivel, DamageSource fuente, float dano, CallbackInfoReturnable<Boolean> cir) {
		Entity yo = (Entity) (Object) this;
		if (Proteccion.guardada(yo) && !fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !(fuente.getEntity() instanceof Player j && Proteccion.puedeGolpear(j, yo))) {
			cir.setReturnValue(false);
		}
	}
}
