package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que manda al conectar quien juega con CalvosCraft Launcher: su contraseña y la skin que ha elegido. */
public record LauncherAuthPayload(
	String password,
	String skinSource,
	String skinUrl,
	String skinNick,
	String skinVariant
) implements CustomPacketPayload {
	public static final Type<LauncherAuthPayload> TYPE =
		new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "launcher_auth"));

	public static final StreamCodec<FriendlyByteBuf, LauncherAuthPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(128), LauncherAuthPayload::password,
		ByteBufCodecs.stringUtf8(32), LauncherAuthPayload::skinSource,
		ByteBufCodecs.stringUtf8(512), LauncherAuthPayload::skinUrl,
		ByteBufCodecs.stringUtf8(32), LauncherAuthPayload::skinNick,
		ByteBufCodecs.stringUtf8(16), LauncherAuthPayload::skinVariant,
		LauncherAuthPayload::new
	);

	public LauncherAuthPayload sinClave() {
		return new LauncherAuthPayload("", skinSource, skinUrl, skinNick, skinVariant);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
