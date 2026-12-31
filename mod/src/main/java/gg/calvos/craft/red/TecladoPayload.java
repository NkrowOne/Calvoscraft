package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Abre el teclado de un instrumento. @param nombre el que se lee arriba; @param queda los tics que faltan, si se está probando en la tienda, o cero */
public record TecladoPayload(String instrumento, String nombre, int queda) implements CustomPacketPayload {
	public static final Type<TecladoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "teclado"));
	public static final StreamCodec<FriendlyByteBuf, TecladoPayload> STREAM_CODEC = StreamCodec.of((b, t) -> {
		b.writeUtf(t.instrumento, 32);
		b.writeUtf(t.nombre, 64);
		b.writeVarInt(t.queda);
	}, b -> new TecladoPayload(b.readUtf(32), b.readUtf(64), b.readVarInt()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
