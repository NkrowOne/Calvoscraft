package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * El recordatorio de «Mi perfil» poco después de entrar (juego/Recordatorio): una tarjeta arriba a la izquierda, con lo pendiente y la tecla que lo abre.
 *
 * @param cosas de una a tres
 * @param quedan los tics que está a la vista; con 0, se retira
 */
public record RecordatorioPayload(String titulo, List<Cosa> cosas, int quedan) implements CustomPacketPayload {
	public static final Type<RecordatorioPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "recordatorio"));
	public static final StreamCodec<FriendlyByteBuf, RecordatorioPayload> STREAM_CODEC = StreamCodec.of(RecordatorioPayload::escribir, RecordatorioPayload::leer);

	/**
	 * @param figura la miniatura de textures/gui/titulo
	 * @param debajo lo que se puede hacer con ello, en una o dos palabras
	 * @param cuantas el número de la esquina; con menos de 2, no lleva
	 */
	public record Cosa(String figura, String nombre, String debajo, int cuantas) {
	}

	private static void escribir(FriendlyByteBuf b, RecordatorioPayload r) {
		b.writeUtf(r.titulo);
		b.writeVarInt(r.cosas.size());
		for (Cosa c : r.cosas) {
			b.writeUtf(c.figura);
			b.writeUtf(c.nombre);
			b.writeUtf(c.debajo);
			b.writeVarInt(c.cuantas);
		}
		b.writeVarInt(r.quedan);
	}

	private static RecordatorioPayload leer(FriendlyByteBuf b) {
		String titulo = b.readUtf();
		List<Cosa> cosas = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			cosas.add(new Cosa(b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt()));
		}
		return new RecordatorioPayload(titulo, cosas, b.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
