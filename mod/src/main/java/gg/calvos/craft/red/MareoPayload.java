package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Cuánto se le mueve la vista a quien ha bebido de más (juego/Mareo). @param cuanto de 0 a 1 */
public record MareoPayload(float cuanto) implements CustomPacketPayload {
	public static final Type<MareoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "mareo"));
	public static final StreamCodec<FriendlyByteBuf, MareoPayload> STREAM_CODEC = StreamCodec.of((b, m) -> b.writeFloat(m.cuanto), b -> new MareoPayload(b.readFloat()));

	@Override
	public Type<MareoPayload> type() {
		return TYPE;
	}
}
