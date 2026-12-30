package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que la lista de jugadores enseña de cada uno y el juego no sabe por sí mismo. El nombre, la cara y la conexión ya los tiene. */
public record ListaPayload(int plazas, List<Jugador> jugadores) implements CustomPacketPayload {
	/** Se manda por su número de orden: los nuevos, siempre al final. */
	public enum Lugar {
		NINGUNO, ENTRANDO, CIUDAD, PARCELA, VISITA, SALVAJE, NETHER, END, JUEGOS;

		private static final Lugar[] TODOS = values();
	}

	/** @param titulo el que lleva en el chat, o vacío */
	public record Jugador(UUID id, Lugar lugar, boolean ausente, boolean admin, String titulo, int color) {
	}

	public static final Type<ListaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "lista"));
	public static final StreamCodec<FriendlyByteBuf, ListaPayload> STREAM_CODEC = StreamCodec.of(ListaPayload::escribir, ListaPayload::leer);

	private static void escribir(FriendlyByteBuf b, ListaPayload lista) {
		b.writeVarInt(lista.plazas);
		b.writeVarInt(lista.jugadores.size());
		for (Jugador j : lista.jugadores) {
			b.writeUUID(j.id);
			b.writeVarInt(j.lugar.ordinal());
			b.writeBoolean(j.ausente);
			b.writeBoolean(j.admin);
			b.writeUtf(j.titulo, 64);
			b.writeInt(j.color);
		}
	}

	private static ListaPayload leer(FriendlyByteBuf b) {
		int plazas = b.readVarInt();
		List<Jugador> jugadores = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			UUID id = b.readUUID();
			int lugar = b.readVarInt();
			jugadores.add(new Jugador(id, lugar >= 0 && lugar < Lugar.TODOS.length ? Lugar.TODOS[lugar] : Lugar.NINGUNO, b.readBoolean(), b.readBoolean(), b.readUtf(64), b.readInt()));
		}
		return new ListaPayload(plazas, jugadores);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
