package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que ha elegido el jugador en CalvosCraft Launcher: «login» o «register». Llega justo antes que LauncherAuthPayload, y aparte, para que valgan las versiones anteriores. */
public record LauncherAccion(String accion) implements CustomPacketPayload {
	public static final String ENTRAR = "login";
	public static final String REGISTRAR = "register";
	public static final Type<LauncherAccion> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "launcher_account"));
	public static final StreamCodec<FriendlyByteBuf, LauncherAccion> STREAM_CODEC =
		StreamCodec.composite(ByteBufCodecs.stringUtf8(16), LauncherAccion::accion, LauncherAccion::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
