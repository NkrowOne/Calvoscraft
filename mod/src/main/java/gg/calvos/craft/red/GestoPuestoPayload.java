package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Algo que hace una sola vez la criatura que lleva puesta un jugador, como rugir con el disfraz de dinosaurio (cliente/CriaturaPuesta.java). @param modelo el de {@link EspaldaPayload} */
public record GestoPuestoPayload(UUID quien, String modelo, String gesto) implements CustomPacketPayload {
	public static final Type<GestoPuestoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "gesto_puesto"));
	public static final StreamCodec<FriendlyByteBuf, GestoPuestoPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		b.writeUUID(p.quien);
		b.writeUtf(p.modelo);
		b.writeUtf(p.gesto);
	}, b -> new GestoPuestoPayload(b.readUUID(), b.readUtf(), b.readUtf()));

	@Override
	public Type<GestoPuestoPayload> type() {
		return TYPE;
	}
}
