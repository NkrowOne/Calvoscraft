package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que contesta el servidor a algo pedido desde el mapa. Sale sobre él, porque con el mapa abierto no se ve el chat. */
public record AvisoMapaPayload(String texto) implements CustomPacketPayload {
	public static final Type<AvisoMapaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "aviso_mapa"));
	public static final StreamCodec<FriendlyByteBuf, AvisoMapaPayload> STREAM_CODEC = StreamCodec.of((b, p) -> b.writeUtf(p.texto), b -> new AvisoMapaPayload(b.readUtf()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
