package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.authlib.GameProfile;
import java.util.Collection;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.server.MinecraftServer.ServerResourcePackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Los gráficos son obligatorios, menos en Bedrock. */
@Pseudo
@Mixin(targets = "eu.pb4.polymer.autohost.impl.providers.AbstractProvider")
abstract class AbstractProviderMixin {
	/**
	 * Geyser no puede cargarlos: si son obligatorios contesta que ya los tiene, y a los de Bedrock les llegarían
	 * los menús dibujados, que allí se ven rotos. Si no lo son, dice la verdad y salen los menús sencillos.
	 */
	@ModifyReturnValue(method = "getProperties", at = @At("RETURN"))
	private Collection<ServerResourcePackInfo> calvoscraft$bedrock(Collection<ServerResourcePackInfo> paquetes, PacketContext contexto) {
		GameProfile quien = contexto.get(PacketContext.GAME_PROFILE);
		if (quien == null || quien.id().getMostSignificantBits() != 0) {
			return paquetes;
		}
		return paquetes.stream().map(p -> new ServerResourcePackInfo(p.id(), p.url(), p.hash(), false, p.prompt())).toList();
	}
}
