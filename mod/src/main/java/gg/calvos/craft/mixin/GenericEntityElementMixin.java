package gg.calvos.craft.mixin;

import eu.pb4.polymer.virtualentity.api.elements.GenericEntityElement;
import eu.pb4.polymer.virtualentity.api.elements.TextDisplayElement;
import gg.calvos.craft.ciudad.Tumbas;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El texto de la tumba está pensado para una cabeza en el suelo: en Bedrock taparía la lápida, así que va encima. */
@Mixin(value = GenericEntityElement.class, remap = false)
abstract class GenericEntityElementMixin {
	@Inject(method = "startWatching", at = @At("RETURN"))
	private void calvoscraft$textoDeTumba(ServerPlayer jugador, Consumer<Packet<ClientGamePacketListener>> mandar, CallbackInfo ci) {
		if ((Object) this instanceof TextDisplayElement texto) {
			Tumbas.subirTexto(texto, jugador, mandar);
		}
	}
}
