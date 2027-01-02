package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Un jugador espera, sale, llega o se queda (ciudad/EnCubos). Lo dibuja el ordenador de cada uno, con la ropa que lleve puesta.
 *
 * @param quien su número de entidad
 * @param fase  el puesto en EnCubos.Fase
 * @param tics  lo que dura la espera
 */
public record CubosPayload(int quien, int fase, int tics, double x, double y, double z) implements CustomPacketPayload {
	public static final Type<CubosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "cubos"));
	public static final StreamCodec<FriendlyByteBuf, CubosPayload> STREAM_CODEC = StreamCodec.of(
		(b, c) -> b.writeVarInt(c.quien).writeByte(c.fase).writeVarInt(c.tics).writeDouble(c.x).writeDouble(c.y).writeDouble(c.z),
		b -> new CubosPayload(b.readVarInt(), b.readByte(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble())
	);

	@Override
	public Type<CubosPayload> type() {
		return TYPE;
	}
}
