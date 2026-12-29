package gg.calvos.craft.mixin;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Solstice manda a todos, veinte veces por segundo, el nombre que tiene cada jugador en la lista: con 30 personas son
 * 18.000 envíos por segundo. Se manda en el acto si cambia y, si no, una vez cada cinco segundos.
 */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
	@Unique
	private static final EnumSet<Action> CALVOSCRAFT$NOMBRE = EnumSet.of(Action.UPDATE_DISPLAY_NAME, Action.UPDATE_LISTED);
	@Unique
	private static final int CALVOSCRAFT$REPASO = 5 * 20;

	@Unique
	private record Enviado(Component nombre, boolean visible, int cuando) {
	}

	@Unique
	private final Map<UUID, Enviado> calvoscraft$enviados = new HashMap<>();

	@Shadow
	@Final
	private MinecraftServer server;

	@Inject(method = "broadcastAll(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$sinRepetir(Packet<?> paquete, CallbackInfo ci) {
		if (!(paquete instanceof ClientboundPlayerInfoUpdatePacket p) || p.entries().size() != 1 || !p.actions().equals(CALVOSCRAFT$NOMBRE)) {
			return;
		}
		ClientboundPlayerInfoUpdatePacket.Entry e = p.entries().getFirst();
		int ahora = this.server.getTickCount();
		Enviado antes = this.calvoscraft$enviados.get(e.profileId());
		if (antes != null && ahora - antes.cuando < CALVOSCRAFT$REPASO && antes.visible == e.listed() && Objects.equals(antes.nombre, e.displayName())) {
			ci.cancel();
		} else {
			this.calvoscraft$enviados.put(e.profileId(), new Enviado(e.displayName(), e.listed(), ahora));
		}
	}

	@Inject(method = "remove", at = @At("HEAD"))
	private void calvoscraft$olvidar(ServerPlayer j, CallbackInfo ci) {
		this.calvoscraft$enviados.remove(j.getUUID());
	}
}
