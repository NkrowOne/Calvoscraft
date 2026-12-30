package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.juego.Visible;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Prioridad mayor que la de Vanish: hay que decidir antes que él, que cambia el aviso si el jugador está oculto. */
@Mixin(value = PlayerList.class, priority = 2000)
abstract class EntradaVisibleMixin {
	@WrapOperation(
		method = "placeNewPlayer",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V")
	)
	private void calvoscraft$avisar(PlayerList lista, Component aviso, boolean encima, Operation<Void> original, @Local(argsOnly = true) ServerPlayer j) {
		Visible.alEntrar(j, () -> original.call(lista, aviso, encima));
	}
}
