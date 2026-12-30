package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.juego.Escritura;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Ordenes;
import gg.calvos.craft.juego.Pirateo;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** En las parcelas no se crean explosivos ni otras cosas que afecten a todo el servidor. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	/** En la prueba de colores de las bases, cada botón es una orden: pulsar deprisa no es hacer spam. */
	@Inject(method = "detectCommandRateSpam", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$pruebaDeColores(CallbackInfo ci) {
		if (Pirateo.probando(this.player)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleSetCreativeModeSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;hasInfiniteMaterials()Z"), cancellable = true)
	private void calvoscraft$vetados(ServerboundSetCreativeModeSlotPacket paquete, CallbackInfo ci) {
		if (Obra.activa(this.player) && Obra.vetado(paquete.itemStack())) {
			this.player.inventoryMenu.sendAllDataToRemote();
			ci.cancel();
		}
	}

	@ModifyVariable(method = "parseCommand", at = @At("HEAD"), argsOnly = true)
	private String calvoscraft$sinTildes(String orden) {
		var comandos = this.player.level().getServer().getCommands().getDispatcher();
		var quien = this.player.createCommandSourceStack();
		return Escritura.corregir(comandos, quien, Ordenes.corregir(comandos, quien, orden));
	}

	/** Las alforjas de lo creado solo las abre quien está creando. */
	@WrapOperation(
		method = "handlePlayerCommand",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/HasCustomInventoryScreen;openCustomInventoryScreen(Lnet/minecraft/world/entity/player/Player;)V")
	)
	private void calvoscraft$alforjas(HasCustomInventoryScreen montura, Player j, Operation<Void> original) {
		if (Obra.creada((Entity) montura) == Obra.activa(j)) {
			original.call(montura, j);
		} else {
			j.stopRiding();
		}
	}
}
