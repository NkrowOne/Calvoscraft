package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que el jugador contesta a una tarjeta. Solo dice cuál y si acepta: lo que ocurre lo decide el servidor. */
public record RespuestaPayload(String id, boolean acepta) implements CustomPacketPayload {
	public static final Type<RespuestaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "respuesta"));
	public static final StreamCodec<FriendlyByteBuf, RespuestaPayload> STREAM_CODEC = StreamCodec.of((b, r) -> {
		b.writeUtf(r.id, 128);
		b.writeBoolean(r.acepta);
	}, b -> new RespuestaPayload(b.readUtf(128), b.readBoolean()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
