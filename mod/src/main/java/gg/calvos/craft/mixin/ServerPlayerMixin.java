package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.juego.Avisos;
import gg.calvos.craft.juego.Chat;
import gg.calvos.craft.juego.Juegos;
import gg.calvos.craft.juego.ObjetoBase;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Peticiones;
import gg.calvos.craft.juego.Personales;
import gg.calvos.craft.juego.Propio;
import gg.calvos.craft.juego.Prueba;
import gg.calvos.craft.juego.VentanasDeMods;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.util.Prediction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** El modo creativo de las parcelas: lo que se suelta desaparece, no suma en los encargos y se acaba en cuanto se sale. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@ModifyReturnValue(method = "broadcastToPlayer", at = @At("RETURN"))
	private boolean calvoscraft$soloMira(boolean ve, ServerPlayer para) {
		return ve && !Juegos.oculto((ServerPlayer) (Object) this, para);
	}

	@Inject(
		method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("HEAD"), cancellable = true
	)
	private void calvoscraft$sinSoltar(ItemStack objeto, boolean aMano, Prediction prediccion, CallbackInfoReturnable<ItemEntity> cir) {
		if (Obra.activa((ServerPlayer) (Object) this) || Juegos.juega((ServerPlayer) (Object) this) || ObjetoBase.es(objeto)) {
			cir.setReturnValue(null);
		} else if (Propio.suyo((ServerPlayer) (Object) this, objeto)) {
			Propio.alBaul((ServerPlayer) (Object) this, objeto);
			cir.setReturnValue(null);
		} else {
			Personales.soltar((ServerPlayer) (Object) this, objeto);
		}
	}

	/** Las ventanas de los mods con dibujo, sin él para quien no puede verlo. */
	@ModifyExpressionValue(method = "openMenu", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/MenuProvider;getDisplayName()Lnet/minecraft/network/chat/Component;"))
	private Component calvoscraft$titulo(Component titulo) {
		return VentanasDeMods.para((ServerPlayer) (Object) this, titulo);
	}

	/** El Centinela, las torretas y el instrumento que se prueba no se tiran. */
	@Inject(method = "drop(Z)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$seQueda(boolean todos, CallbackInfo ci) {
		ServerPlayer yo = (ServerPlayer) (Object) this;
		if (ObjetoBase.es(yo.getMainHandItem())) {
			ObjetoBase.avisar(yo);
			yo.inventoryMenu.sendAllDataToRemote();
			ci.cancel();
		} else if (Propio.suyo(yo, yo.getMainHandItem())) {
			Propio.avisar(yo);
			yo.inventoryMenu.sendAllDataToRemote();
			ci.cancel();
		}
	}

	/** Las armas especiales y los objetos propios no van a la tumba. */
	@WrapMethod(method = "die")
	private void calvoscraft$conserva(DamageSource golpe, Operation<Void> original) {
		ServerPlayer yo = (ServerPlayer) (Object) this;
		Personales.soltar(yo);
		Propio.apartar(yo);
		try {
			original.call(golpe);
		} finally {
			Propio.reponer(yo);
		}
	}

	@Inject(method = "awardStat(Lnet/minecraft/stats/Stat;I)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinContar(Stat<?> cual, int cuanto, CallbackInfo ci) {
		if ((Obra.noCuenta((ServerPlayer) (Object) this) || Juegos.juega((ServerPlayer) (Object) this)) && !Obra.cuenta(cual)) {
			ci.cancel();
		}
	}

	@Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;", at = @At("RETURN"))
	private void calvoscraft$alLlegar(TeleportTransition viaje, CallbackInfoReturnable<ServerPlayer> cir) {
		// El juego sigue creyendo que pisa el bloque de antes, y lo busca en el mundo nuevo: sin generar, todos esperaban por él.
		((ServerPlayer) (Object) this).mainSupportingBlockPos = Optional.empty();
		Prueba.alViajar((ServerPlayer) (Object) this);
		Obra.revisar((ServerPlayer) (Object) this);
		Juegos.revisar((ServerPlayer) (Object) this);
	}

	/** La invitación a un grupo de voz sale en una tarjeta. */
	@Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$voz(Component mensaje, CallbackInfo ci) {
		if (Peticiones.voz((ServerPlayer) (Object) this, mensaje)) {
			ci.cancel();
		}
	}

	/** Lo que sale encima de la barra de objetos, con la letra a su tamaño; lo demás va al chat, con su letra y sus colores. */
	@ModifyVariable(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), argsOnly = true)
	private Component calvoscraft$tamano(Component mensaje, Component mismo, boolean encima) {
		return encima ? Avisos.ajustar((ServerPlayer) (Object) this, mensaje) : Chat.ajustar((ServerPlayer) (Object) this, mensaje);
	}

	/** La barca o el caballo con el que alguien se fue estando en una parcela sigue siendo suyo al volver. */
	@WrapMethod(method = "loadAndSpawnParentVehicle")
	private void calvoscraft$conSuMontura(ValueInput datos, Operation<Void> original) {
		Obra.conMontura(() -> original.call(datos));
	}
}
