package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Peticiones;
import gg.calvos.craft.juego.Viajes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las peticiones de teletransporte salen en una tarjeta en vez de en el chat. */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.modules.teleportRequest.TeleportRequestModule", remap = false)
abstract class SolsticeViajesMixin {
	@Unique
	private int calvoscraft$dura;

	@Inject(method = "requestTo", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$esperaVenir(ServerPlayer quien, ServerPlayer destino, CallbackInfo ci) {
		if (!Peticiones.puedePedirViaje(quien, destino)) {
			ci.cancel();
		}
	}

	@Inject(method = "requestToHere", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$esperaIr(ServerPlayer quien, ServerPlayer destino, boolean avisar, CallbackInfo ci) {
		if (!Peticiones.puedePedirViaje(quien, destino)) {
			ci.cancel();
		}
	}

	@ModifyArg(
		method = {"requestTo", "requestToHere"}, index = 1,
		at = @At(value = "INVOKE", target = "Lme/alexdevs/solstice/modules/teleportRequest/data/Request;<init>(Lnet/minecraft/server/level/ServerPlayer;ILme/alexdevs/solstice/modules/teleportRequest/data/Request$Direction;)V")
	)
	private int calvoscraft$dura(int segundos) {
		this.calvoscraft$dura = segundos;
		return segundos;
	}

	@WrapOperation(method = "requestTo", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/server/level/ServerPlayer;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"))
	private void calvoscraft$venir(ServerPlayer j, Component mensaje, Operation<Void> original, ServerPlayer quien, ServerPlayer destino) {
		if (!Peticiones.viaje(j, quien, false, this.calvoscraft$dura)) {
			original.call(j, mensaje);
		}
	}

	@WrapOperation(method = "requestToHere", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/server/level/ServerPlayer;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"))
	private void calvoscraft$ir(ServerPlayer j, Component mensaje, Operation<Void> original, ServerPlayer quien, ServerPlayer destino, boolean avisar) {
		if (!Peticiones.viaje(j, quien, true, this.calvoscraft$dura)) {
			original.call(j, mensaje);
		}
	}

	@ModifyExpressionValue(
		method = "acceptRequest",
		at = @At(value = "INVOKE", target = "Lme/alexdevs/solstice/modules/teleportRequest/data/Request;getSource()Lnet/minecraft/server/level/ServerPlayer;")
	)
	private ServerPlayer calvoscraft$aceptada(ServerPlayer quien, @Local(argsOnly = true) ServerPlayer j) {
		Peticiones.viajeAceptado(j, quien);
		return calvoscraft$contestada(quien, j);
	}

	@Inject(method = "acceptRequest", at = @At("RETURN"))
	private void calvoscraft$empezado(CallbackInfo ci) {
		Viajes.acordado();
	}

	@ModifyExpressionValue(
		method = "refuseRequest",
		at = @At(value = "INVOKE", target = "Lme/alexdevs/solstice/modules/teleportRequest/data/Request;getSource()Lnet/minecraft/server/level/ServerPlayer;")
	)
	private ServerPlayer calvoscraft$rechazada(ServerPlayer quien, @Local(argsOnly = true) ServerPlayer j) {
		return calvoscraft$contestada(quien, j);
	}

	@Unique
	private static ServerPlayer calvoscraft$contestada(ServerPlayer quien, ServerPlayer j) {
		Peticiones.viajeContestado(j, quien);
		// Si quien la envió ha reaparecido o ha vuelto a entrar, viaja con su personaje de ahora.
		ServerPlayer ahora = CalvosCraft.servidor().getPlayerList().getPlayer(quien.getUUID());
		return ahora == null ? quien : ahora;
	}
}
