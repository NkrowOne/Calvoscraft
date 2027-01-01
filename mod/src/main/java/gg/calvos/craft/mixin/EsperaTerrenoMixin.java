package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gg.calvos.craft.Terreno;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Quien llega a una zona sin preparar se detiene en el borde hasta que está lista (ver {@link Terreno}). */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class EsperaTerrenoMixin {
	@Shadow
	public ServerPlayer player;

	@Shadow
	public abstract void teleport(PositionMoveRotation destino, Set<Relative> relativo);

	@Inject(method = "handlePlayerPositionChange", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$aPie(double x, double y, double z, float giro, float inclinacion, boolean enSuelo, boolean choca, CallbackInfo ci) {
		if (this.player.isSpectator()) {
			return; // Los espectadores atraviesan el terreno, esté o no.
		}
		ServerLevel nivel = this.player.level();
		if (!Terreno.hay(nivel, this.player.getX(), this.player.getZ())) {
			// Acaba de teletransportarse: se le empieza a mandar lo de alrededor, y se moverá cuando esté su sitio.
			nivel.getChunkSource().move(this.player);
			ci.cancel();
		} else if (!this.player.isPassenger() && !Terreno.hay(nivel, x, z)) {
			this.teleport(new PositionMoveRotation(this.player.position(), Vec3.ZERO, 0, 0), Terreno.SOLO_POSICION);
			ci.cancel();
		}
	}

	/** El juego mira igualmente qué bloque tienen debajo los espectadores: si el terreno no está creado, ninguno. */
	@WrapMethod(method = "handlePlayerPositionChange")
	private void calvoscraft$espectador(double x, double y, double z, float giro, float inclinacion, boolean enSuelo, boolean choca, Operation<Void> mover) {
		boolean antes = Terreno.sinCrear;
		Terreno.sinCrear = antes || this.player.isSpectator();
		try {
			mover.call(x, y, z, giro, inclinacion, enSuelo, choca);
		} finally {
			Terreno.sinCrear = antes;
		}
	}

	@Inject(
		method = "handleMoveVehicle",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
			shift = At.Shift.AFTER
		),
		cancellable = true
	)
	private void calvoscraft$montado(ServerboundMoveVehiclePacket paquete, CallbackInfo ci) {
		Vec3 destino = paquete.movingTo().position();
		if (Double.isFinite(destino.x) && Double.isFinite(destino.z) && !Terreno.hay(this.player.level(), destino.x, destino.z)) {
			Entity montura = this.player.getRootVehicle();
			if (montura != this.player) {
				((ServerGamePacketListenerImpl) (Object) this).send((Packet<?>) ClientboundMoveVehiclePacket.fromEntity(montura));
			}
			ci.cancel();
		}
	}
}
