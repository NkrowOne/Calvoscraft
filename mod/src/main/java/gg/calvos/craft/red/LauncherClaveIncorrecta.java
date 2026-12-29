package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Avisa al cliente de que la contraseña que guarda CalvosCraft Launcher no es la buena, para que no la repita y la vuelva a pedir. */
public record LauncherClaveIncorrecta() implements CustomPacketPayload {
	public static final Type<LauncherClaveIncorrecta> TYPE =
		new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "launcher_wrong_password"));
	public static final StreamCodec<FriendlyByteBuf, LauncherClaveIncorrecta> STREAM_CODEC = StreamCodec.unit(new LauncherClaveIncorrecta());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
