package gg.calvos.craft.mixin;

import com.mojang.authlib.GameProfile;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.red.CuentasFloodgate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLoginPacketListenerImpl.class)
abstract class ServerLoginPacketListenerImplMixin {
	@Shadow
	@Final
	private Connection connection;

	/** Quien viene de Bedrock con la cuenta unida lleva el identificador de Java: se apunta en su conexión de dónde viene. */
	@Inject(method = "startClientVerification", at = @At("HEAD"))
	private void calvoscraft$deDonde(GameProfile perfil, CallbackInfo ci) {
		if (FabricLoader.getInstance().isModLoaded("floodgate") && CuentasFloodgate.unida(((ConnectionAccessor) this.connection).calvoscraft$canal())) {
			Bedrock.marcarUnida(this.connection);
		}
	}
}
