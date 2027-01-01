package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * El recordatorio de «Mi perfil» poco después de entrar (juego/Recordatorio): una tarjeta al lado del minimapa, con un asunto pendiente cada vez y la tecla que abre el menú.
 *
 * @param notas de una a tres, primero la más importante
 * @param mas los asuntos que no caben
 * @param quedan los tics que está a la vista; con 0, se retira
 */
public record RecordatorioPayload(List<Nota> notas, int mas, int quedan) implements CustomPacketPayload {
	public static final Type<RecordatorioPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "recordatorio"));
	public static final StreamCodec<FriendlyByteBuf, RecordatorioPayload> STREAM_CODEC = StreamCodec.of(RecordatorioPayload::escribir, RecordatorioPayload::leer);

	/**
	 * @param figura la miniatura de textures/gui/titulo
	 * @param texto qué hacer, en dos líneas de unas 13 letras
	 */
	public record Nota(String figura, String texto) {
	}

	private static void escribir(FriendlyByteBuf b, RecordatorioPayload r) {
		b.writeVarInt(r.notas.size());
		for (Nota n : r.notas) {
			b.writeUtf(n.figura);
			b.writeUtf(n.texto);
		}
		b.writeVarInt(r.mas);
		b.writeVarInt(r.quedan);
	}

	private static RecordatorioPayload leer(FriendlyByteBuf b) {
		List<Nota> notas = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			notas.add(new Nota(b.readUtf(), b.readUtf()));
		}
		return new RecordatorioPayload(notas, b.readVarInt(), b.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
