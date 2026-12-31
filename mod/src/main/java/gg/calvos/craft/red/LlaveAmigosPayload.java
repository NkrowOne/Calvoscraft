package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** La llave con la que CalvosCraft Launcher ve y cambia los amigos de quien la recibe. No da acceso a la cuenta. */
public record LlaveAmigosPayload(String llave) implements CustomPacketPayload {
	public static final Type<LlaveAmigosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "launcher_friends"));
	public static final StreamCodec<FriendlyByteBuf, LlaveAmigosPayload> STREAM_CODEC =
		StreamCodec.composite(ByteBufCodecs.stringUtf8(64), LlaveAmigosPayload::llave, LlaveAmigosPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
