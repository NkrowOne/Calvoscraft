package gg.calvos.craft.mixin;

import gg.calvos.craft.juego.Juegos;
import gg.calvos.craft.juego.Logros;
import gg.calvos.craft.juego.Obra;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
abstract class PlayerAdvancementsMixin {
	@Shadow
	private ServerPlayer player;

	/** Lo que se hace en una partida de los juegos o en modo creativo, o con lo creado en él, no es un logro, y además daría monedas. */
	@Inject(method = "award", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$soloDeVerdad(AdvancementHolder logro, String paso, CallbackInfoReturnable<Boolean> cir) {
		if (Obra.noCuenta(this.player) || Juegos.juega(this.player)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "award", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/AdvancementRewards;grant(Lnet/minecraft/server/level/ServerPlayer;)V"))
	private void calvoscraft$monedas(AdvancementHolder logro, String paso, CallbackInfoReturnable<Boolean> cir) {
		Logros.hecho(this.player, logro);
	}
}
