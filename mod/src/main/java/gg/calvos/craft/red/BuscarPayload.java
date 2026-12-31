package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que lleva escrito quien busca a un jugador en una ventana (juego/Buscador).
 *
 * @param uso para qué busca: decide qué se explica de cada uno y qué ocurre al elegirlo
 */
public record BuscarPayload(String uso, String escrito) implements CustomPacketPayload {
	/** Con cuántas letras se empieza a buscar, y cuántas caben en la casilla. */
	public static final int LETRAS = 3, LARGO = 32;
	public static final Type<BuscarPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "buscar"));
	public static final StreamCodec<FriendlyByteBuf, BuscarPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		b.writeUtf(p.uso, LARGO);
		b.writeUtf(p.escrito, LARGO);
	}, b -> new BuscarPayload(b.readUtf(LARGO), b.readUtf(LARGO)));

	/** El punto de las cuentas de Bedrock no cuenta como letra. */
	public static boolean bastan(String escrito) {
		String t = escrito.strip();
		return t.length() - (t.startsWith(".") ? 1 : 0) >= LETRAS;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
