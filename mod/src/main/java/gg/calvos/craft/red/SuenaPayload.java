package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que toca alguien cercano, para que cada juego lo haga sonar. @param quien su número de entidad; @param que y n, como en {@link TocarPayload}; @param volumen el suyo, de 0 a 2 */
public record SuenaPayload(int quien, String instrumento, byte que, byte n, float volumen) implements CustomPacketPayload {
	public static final Type<SuenaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "suena"));
	public static final StreamCodec<FriendlyByteBuf, SuenaPayload> STREAM_CODEC = StreamCodec.of((b, s) -> {
		b.writeVarInt(s.quien);
		b.writeUtf(s.instrumento, 32);
		b.writeByte(s.que);
		b.writeByte(s.n);
		b.writeFloat(s.volumen);
	}, b -> new SuenaPayload(b.readVarInt(), b.readUtf(32), b.readByte(), b.readByte(), b.readFloat()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
