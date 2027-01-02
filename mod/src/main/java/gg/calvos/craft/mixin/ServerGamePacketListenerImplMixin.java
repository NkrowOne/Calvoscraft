package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.juego.Escritura;
import gg.calvos.craft.juego.Expositor;
import gg.calvos.craft.juego.MenuTumba;
import gg.calvos.craft.juego.Muestrario;
import gg.calvos.craft.juego.Obra;
import gg.calvos.craft.juego.Ordenes;
import gg.calvos.craft.juego.Pirateo;
import gg.calvos.craft.juego.Pollo;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** En las parcelas no se crean explosivos ni otras cosas que afecten a todo el servidor. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	/** Lo que corre una barca sobre hielo. */
	@Unique
	private static final double BLOQUES_POR_TICK = 2;
	@Unique
	private long calvoscraft$ultimoVehiculo = System.nanoTime();
	@Unique
	private int calvoscraft$tickVehiculo;
	@Unique
	private double calvoscraft$limiteVehiculo = 100;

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

	/** Una copia de adorno llega con lo que diga el cliente: vale la de nuestro catálogo. */
	@ModifyExpressionValue(method = "handleSetCreativeModeSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ServerboundSetCreativeModeSlotPacket;itemStack()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack calvoscraft$copiaDeVerdad(ItemStack i) {
		return Muestrario.es(i) ? Muestrario.deVerdad(i) : i;
	}

	/** Un menú que se abre justo al cerrar otro no se cierra con el aviso atrasado del primero: se quedaría a la vista sin que nadie lo atienda. */
	@Inject(method = "handleContainerClose", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;doCloseContainer()V"), cancellable = true)
	private void calvoscraft$soloElSuyo(ServerboundContainerClosePacket paquete, CallbackInfo ci) {
		if (paquete.getContainerId() != 0 && paquete.getContainerId() != this.player.containerMenu.containerId) {
			ci.cancel();
		}
	}

	/** Cuando algo no deja tocar un bloque, Minecraft dice siempre que se ha llegado al límite de altura. Aquí, lo que no se deja tocar son las tumbas protegidas de otros. */
	@WrapOperation(method = "handleUseItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;sendBuildLimitMessage(ZI)V", ordinal = 5))
	private void calvoscraft$tumbaAjena(ServerPlayer j, boolean arriba, int limite, Operation<Void> original, ServerboundUseItemOnPacket paquete) {
		MenuTumba.ajena(j, paquete.hitResult().getBlockPos());
	}

	/** El clic izquierdo, también donde no se puede construir: allí el juego no dice qué bloque se golpea. */
	@Inject(method = "handlePunch", at = @At("TAIL"))
	private void calvoscraft$clicIzquierdo(ServerboundPunchPacket paquete, CallbackInfo ci) {
		Expositor.golpe(this.player);
		Pollo.clic(this.player);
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

	/**
	 * Al caer de un salto, Minecraft cree que el jugador pisa el aire: mira dónde estaba y no dónde cae. Lo apuntaba y le reenviaba el suelo.
	 * Si hay suelo donde cae, no pasa nada; así, el reenvío queda libre para cuando de verdad ve un bloque que no existe.
	 */
	@WrapOperation(method = "handlePlayerPositionChange", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;forceSendPlayerSupportBlocks()V"))
	private void calvoscraft$soloSinSuelo(
		ServerGamePacketListenerImpl conexion, Operation<Void> original, @Local(argsOnly = true, ordinal = 0) double x, @Local(argsOnly = true, ordinal = 1) double y, @Local(argsOnly = true, ordinal = 2) double z
	) {
		double lado = this.player.getBbWidth() / 2;
		AABB pies = new AABB(x - lado, y - 0.05, z - lado, x + lado, y - 0.001, z + lado);
		if (this.player.level().noCollision(this.player, pies)) {
			original.call(conexion);
		}
	}

	/**
	 * Tras un parón del servidor o de la conexión, los movimientos de una barca o una montura llegan juntos y Minecraft los tomaba por trampas:
	 * la devolvía atrás. Lo que se le permite avanzar crece con el tiempo que llevaba sin llegar ninguno, hasta tres segundos.
	 */
	@ModifyExpressionValue(method = "handleMoveVehicle", at = @At(value = "CONSTANT", args = "doubleValue=100.0"))
	private double calvoscraft$trasUnParon(double limite) {
		long ahora = System.nanoTime();
		int tick = this.player.level().getServer().getTickCount();
		if (tick != this.calvoscraft$tickVehiculo) {
			this.calvoscraft$tickVehiculo = tick;
			double espera = Math.clamp((ahora - this.calvoscraft$ultimoVehiculo) / 50_000_000.0 - 1, 0, 60);
			double lejos = Math.sqrt(limite) + BLOQUES_POR_TICK * espera;
			this.calvoscraft$limiteVehiculo = lejos * lejos;
		}
		this.calvoscraft$ultimoVehiculo = ahora;
		return this.calvoscraft$limiteVehiculo;
	}
}
