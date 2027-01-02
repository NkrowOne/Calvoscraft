package gg.calvos.craft.red;

import gg.calvos.craft.Bedrock;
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

	/** Lo ocupa el byte alto del color del título, que estaba libre: así una versión anterior del modpack o del servidor sigue leyendo la lista. */
	private static final int CON_LAUNCHER = 1 << 24, AMIGO = 1 << 25, BEDROCK = 1 << 26;
	/** Los dos bits siguientes dicen el aparato. Un modpack anterior no los mira y enseña su icono de Bedrock. */
	private static final int APARATO = 27;

	/**
	 * @param amigo si es amigo de quien recibe la lista
	 * @param launcher si ha abierto el juego con CalvosCraft Launcher
	 * @param bedrock desde qué juega en Minecraft Bedrock, o null si juega en Java
	 * @param titulo el que lleva en el chat, o vacío
	 */
	public record Jugador(UUID id, Lugar lugar, boolean ausente, boolean admin, boolean launcher, Bedrock.Aparato bedrock, boolean amigo, String titulo, int color) {
		public Jugador amigo(boolean es) {
			return es == this.amigo ? this : new Jugador(this.id, this.lugar, this.ausente, this.admin, this.launcher, this.bedrock, es, this.titulo, this.color);
		}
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
			b.writeInt(j.color & 0xFFFFFF | (j.launcher ? CON_LAUNCHER : 0) | (j.bedrock == null ? 0 : BEDROCK | j.bedrock.ordinal() << APARATO) | (j.amigo ? AMIGO : 0));
		}
	}

	private static ListaPayload leer(FriendlyByteBuf b) {
		int plazas = b.readVarInt();
		List<Jugador> jugadores = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			UUID id = b.readUUID();
			int lugar = b.readVarInt();
			boolean ausente = b.readBoolean(), admin = b.readBoolean();
			String titulo = b.readUtf(64);
			int color = b.readInt();
			jugadores.add(new Jugador(id, lugar >= 0 && lugar < Lugar.TODOS.length ? Lugar.TODOS[lugar] : Lugar.NINGUNO, ausente, admin, (color & CON_LAUNCHER) != 0, (color & BEDROCK) == 0 ? null : Bedrock.Aparato.TODOS[color >>> APARATO & 3], (color & AMIGO) != 0, titulo, color & 0xFFFFFF));
		}
		return new ListaPayload(plazas, jugadores);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
