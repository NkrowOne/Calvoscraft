package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Proteccion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las estatuas del mod de decoración se protegen como los soportes de armadura. */
@Pseudo
@Mixin(targets = "eu.pb4.polydecorations.entity.StatueEntity")
abstract class MuebleDePieMixin {
	@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$protegida(ServerLevel nivel, DamageSource fuente, float dano, CallbackInfoReturnable<Boolean> cir) {
		Entity yo = (Entity) (Object) this;
		if (Proteccion.guardada(yo) && !(fuente.getEntity() instanceof Player j && Proteccion.puedeGolpear(j, yo))) {
			cir.setReturnValue(false);
		}
	}
}
