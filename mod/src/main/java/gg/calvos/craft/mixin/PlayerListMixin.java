package gg.calvos.craft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.juego.Administradores;
import gg.calvos.craft.juego.Nombres;
import gg.calvos.craft.juego.Visible;
import java.net.SocketAddress;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.IpBanList;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserBanList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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

	/** Mientras el servidor está cerrado solo entran los administradores. */
	@Inject(method = "canPlayerLogin", at = @At("HEAD"), cancellable = true)
	private void calvoscraft$cerrado(SocketAddress direccion, NameAndId quien, CallbackInfoReturnable<Component> cir) {
		Component motivo = Administradores.impideEntrar(quien);
		if (motivo != null) {
			cir.setReturnValue(motivo);
		}
	}

	/** Un administrador principal siempre puede entrar, aunque alguien lo haya bloqueado. */
	@WrapOperation(method = "canPlayerLogin", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/UserBanList;isBanned(Lnet/minecraft/server/players/NameAndId;)Z"))
	private boolean calvoscraft$principal(UserBanList lista, NameAndId quien, Operation<Boolean> original) {
		return original.call(lista, quien) && !Administradores.esPrincipal(quien);
	}

	@WrapOperation(method = "canPlayerLogin", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/IpBanList;isBanned(Ljava/net/SocketAddress;)Z"))
	private boolean calvoscraft$principalPorIp(IpBanList lista, SocketAddress direccion, Operation<Boolean> original, @Local(argsOnly = true) NameAndId quien) {
		return original.call(lista, direccion) && !Administradores.esPrincipal(quien);
	}

	/** Quien ignora a alguien tampoco lee lo que escribe en el chat. */
	@WrapOperation(
		method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Ljava/util/function/Predicate;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;sendChatMessage(Lnet/minecraft/network/chat/OutgoingChatMessage;ZLnet/minecraft/network/chat/ChatType$Bound;)V")
	)
	private void calvoscraft$sinIgnorados(
		ServerPlayer quien, OutgoingChatMessage mensaje, boolean filtrado, ChatType.Bound tipo, Operation<Void> original, @Local(argsOnly = true) ServerPlayer autor
	) {
		if (!Nombres.ignora(quien, autor)) {
			original.call(quien, mensaje, filtrado, tipo);
		}
	}

	@Inject(method = "remove", at = @At("HEAD"))
	private void calvoscraft$olvidar(ServerPlayer j, CallbackInfo ci) {
		this.calvoscraft$enviados.remove(j.getUUID());
	}

	/** Envuelve también lo que añade EasyAuth, que decide aquí quién entra sin contraseña. */
	@WrapMethod(method = "placeNewPlayer")
	private void calvoscraft$deDonde(Connection conexion, ServerPlayer j, CommonListenerCookie datos, Operation<Void> original) {
		Bedrock.alEntrar(j, conexion, () -> {
			Visible.mostrar(j);
			original.call(conexion, j, datos);
		});
	}
}
