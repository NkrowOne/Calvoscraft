package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que lleva cada jugador a la espalda, para dibujarlo pegado al cuerpo (cliente/CapaEspalda.java). Van siempre todos: quien no está, no lleva nada. */
public record EspaldaPayload(List<Puesta> puestas) implements CustomPacketPayload {
	/** @param modelo sin el prefijo del mod; @param color el de la tela; @param baja cuántos píxeles queda su centro por debajo de los hombros; en lo que no es una mochila, cuántos se separa de la espalda */
	public record Puesta(UUID quien, String modelo, int color, float baja) {
	}

	public static final Type<EspaldaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "espalda"));
	public static final StreamCodec<FriendlyByteBuf, EspaldaPayload> STREAM_CODEC = StreamCodec.of(EspaldaPayload::escribir, EspaldaPayload::leer);

	private static void escribir(FriendlyByteBuf b, EspaldaPayload p) {
		b.writeVarInt(p.puestas.size());
		for (Puesta q : p.puestas) {
			b.writeUUID(q.quien);
			b.writeUtf(q.modelo);
			b.writeInt(q.color);
			b.writeFloat(q.baja);
		}
	}

	private static EspaldaPayload leer(FriendlyByteBuf b) {
		List<Puesta> l = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			l.add(new Puesta(b.readUUID(), b.readUtf(), b.readInt(), b.readFloat()));
		}
		return new EspaldaPayload(l);
	}

	@Override
	public Type<EspaldaPayload> type() {
		return TYPE;
	}
}
