package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que hace el jugador en el teclado de un instrumento (cliente/TecladoMusical). @param que ver juego/Timbre; @param n el semitono, o el número de la frase */
public record TocarPayload(byte que, byte n) implements CustomPacketPayload {
	public static final Type<TocarPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "tocar"));
	public static final StreamCodec<FriendlyByteBuf, TocarPayload> STREAM_CODEC = StreamCodec.of((b, t) -> {
		b.writeByte(t.que);
		b.writeByte(t.n);
	}, b -> new TocarPayload(b.readByte(), b.readByte()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
