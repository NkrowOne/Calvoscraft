package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Quiénes se han apuntado al juego que se está convocando (juego/Juegos), en el orden en que han llegado. Sus caras se ven en la tarjeta (cliente/TarjetaJuego).
 *
 * @param minimo los que hacen falta para empezar
 */
public record ParticipantesPayload(int minimo, List<Quien> quienes) implements CustomPacketPayload {
	public record Quien(UUID id, String nombre) {
	}

	public static final Type<ParticipantesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "participantes"));
	public static final StreamCodec<FriendlyByteBuf, ParticipantesPayload> STREAM_CODEC = StreamCodec.of(ParticipantesPayload::escribir, ParticipantesPayload::leer);

	private static void escribir(FriendlyByteBuf b, ParticipantesPayload p) {
		b.writeVarInt(p.minimo);
		b.writeVarInt(p.quienes.size());
		for (Quien q : p.quienes) {
			b.writeUUID(q.id);
			b.writeUtf(q.nombre);
		}
	}

	private static ParticipantesPayload leer(FriendlyByteBuf b) {
		int minimo = b.readVarInt(), n = b.readVarInt();
		List<Quien> quienes = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			quienes.add(new Quien(b.readUUID(), b.readUtf()));
		}
		return new ParticipantesPayload(minimo, quienes);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
