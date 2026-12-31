package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.calvos.craft.Autoguardado;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.ProgressListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** El guardado de cada cinco minutos, repartido en muchos tics (ver {@link Autoguardado}). */
@Mixin(MinecraftServer.class)
abstract class AutoguardadoMixin {
	@WrapMethod(method = "autoSave")
	private void calvoscraft$porPartes(Operation<Void> original) {
		Autoguardado.hacer((MinecraftServer) (Object) this, original::call);
	}

	@WrapOperation(method = "saveEverything", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;saveAll()V"))
	private void calvoscraft$jugadores(PlayerList lista, Operation<Void> original) {
		if (Autoguardado.repartiendo()) {
			Autoguardado.jugadores(lista);
		} else {
			original.call(lista);
		}
	}

	@WrapOperation(method = "saveAllChunks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;save(Lnet/minecraft/util/ProgressListener;ZZ)V"))
	private void calvoscraft$mundos(ServerLevel nivel, ProgressListener avance, boolean esperar, boolean sinGuardar, Operation<Void> original) {
		if (Autoguardado.repartiendo()) {
			Autoguardado.mundo(nivel, sinGuardar);
		} else {
			original.call(nivel, avance, esperar, sinGuardar);
		}
	}
}
