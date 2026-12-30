package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Avisa al cliente de que la cuenta elegida en CalvosCraft Launcher no sirve, por un motivo distinto de una contraseña incorrecta. */
public record LauncherRechazo(String motivo) implements CustomPacketPayload {
	/** Ha iniciado sesión con un nombre que no está registrado. */
	public static final String SIN_CUENTA = "no_account";
	/** Se ha registrado con un nombre que ya tiene cuenta, con otra contraseña. */
	public static final String OCUPADO = "name_taken";
	public static final Type<LauncherRechazo> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "launcher_rejected"));
	public static final StreamCodec<FriendlyByteBuf, LauncherRechazo> STREAM_CODEC =
		StreamCodec.composite(ByteBufCodecs.stringUtf8(32), LauncherRechazo::motivo, LauncherRechazo::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
