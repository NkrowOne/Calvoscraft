package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Abre el teclado de un instrumento, o lo cierra si va vacío. @param nombre el que se lee arriba */
public record TecladoPayload(String instrumento, String nombre) implements CustomPacketPayload {
	public static final Type<TecladoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "teclado"));
	public static final StreamCodec<FriendlyByteBuf, TecladoPayload> STREAM_CODEC = StreamCodec.of((b, t) -> {
		b.writeUtf(t.instrumento, 32);
		b.writeUtf(t.nombre, 64);
	}, b -> new TecladoPayload(b.readUtf(32), b.readUtf(64)));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
