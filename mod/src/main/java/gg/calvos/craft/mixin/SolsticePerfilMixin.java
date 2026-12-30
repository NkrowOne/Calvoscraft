package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.authlib.GameProfile;
import gg.calvos.craft.juego.Nombres;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** /ignorar busca a los jugadores entre los que han entrado en el servidor, no entre las cuentas oficiales de Minecraft. */
@Pseudo
@Mixin(targets = "me.alexdevs.solstice.api.utils.PlayerUtils", remap = false)
abstract class SolsticePerfilMixin {
	@WrapMethod(method = "getProfile(Lnet/minecraft/server/MinecraftServer;Ljava/lang/String;)Ljava/util/Optional;")
	private static Optional<GameProfile> calvoscraft$porNombre(MinecraftServer servidor, String nombre, Operation<Optional<GameProfile>> original) {
		return Nombres.perfil(nombre);
	}

	@WrapMethod(method = "getProfile(Lnet/minecraft/server/MinecraftServer;Ljava/util/UUID;)Ljava/util/Optional;")
	private static Optional<GameProfile> calvoscraft$porId(MinecraftServer servidor, UUID id, Operation<Optional<GameProfile>> original) {
		return Nombres.perfil(id);
	}
}
