package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Un vecino empieza un gesto. @param quien su número de entidad @param cual el puesto del gesto en ademanes.json (ciudad/Ademan) */
public record AdemanPayload(int quien, int cual) implements CustomPacketPayload {
	public static final Type<AdemanPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ademan"));
	public static final StreamCodec<FriendlyByteBuf, AdemanPayload> STREAM_CODEC = StreamCodec.of((b, a) -> b.writeVarInt(a.quien).writeVarInt(a.cual), b -> new AdemanPayload(b.readVarInt(), b.readVarInt()));

	@Override
	public Type<AdemanPayload> type() {
		return TYPE;
	}
}
