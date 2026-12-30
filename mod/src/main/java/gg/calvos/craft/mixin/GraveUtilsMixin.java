package gg.calvos.craft.mixin;

import eu.pb4.graves.other.GraveUtils;
import gg.calvos.craft.juego.MuertesSeguidas;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las muertes seguidas comparten tumba (ver MuertesSeguidas). */
@Mixin(value = GraveUtils.class, remap = false)
abstract class GraveUtilsMixin {
	private static final String CREAR = "createGrave(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V";

	@Inject(method = CREAR, at = @At("HEAD"))
	private static void calvoscraft$brujula(ServerPlayer j, ServerLevel nivel, DamageSource golpe, CallbackInfo ci) {
		MuertesSeguidas.quitarBrujulas(j);
	}

	@Inject(
		method = CREAR, cancellable = true,
		at = @At(value = "INVOKE", target = "Leu/pb4/graves/other/GraveUtils;findGravePosition(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;IZ)Leu/pb4/graves/other/GraveUtils$BlockCheckResult;")
	)
	private static void calvoscraft$acumular(ServerPlayer j, ServerLevel nivel, DamageSource golpe, CallbackInfo ci) {
		if (MuertesSeguidas.acumular(j, golpe)) {
			ci.cancel();
		}
	}

	@Inject(method = CREAR, at = @At("RETURN"))
	private static void calvoscraft$conservar(ServerPlayer j, ServerLevel nivel, DamageSource golpe, CallbackInfo ci) {
		MuertesSeguidas.conservar(j);
	}
}
