package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * El recordatorio de «Mi perfil» poco después de entrar (juego/Recordatorio): una tarjeta arriba a la izquierda, con la tecla que lo abre.
 *
 * @param quedan los tics que está a la vista; con 0, se retira
 */
public record RecordatorioPayload(String figura, String titulo, String detalle, int quedan) implements CustomPacketPayload {
	public static final Type<RecordatorioPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "recordatorio"));
	public static final StreamCodec<FriendlyByteBuf, RecordatorioPayload> STREAM_CODEC = StreamCodec.of(RecordatorioPayload::escribir, RecordatorioPayload::leer);

	private static void escribir(FriendlyByteBuf b, RecordatorioPayload r) {
		b.writeUtf(r.figura);
		b.writeUtf(r.titulo);
		b.writeUtf(r.detalle);
		b.writeVarInt(r.quedan);
	}

	private static RecordatorioPayload leer(FriendlyByteBuf b) {
		return new RecordatorioPayload(b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
