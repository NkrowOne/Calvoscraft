package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Los jugadores que coinciden con lo que se está escribiendo (juego/Buscador).
 *
 * @param escrito a qué contesta: si entretanto se ha escrito otra cosa, no vale
 * @param mas cuántos coinciden además de estos
 */
public record HalladosPayload(String escrito, int mas, List<Fila> filas) implements CustomPacketPayload {
	/** @param orden lo que se ejecuta al elegirlo */
	public record Fila(String nombre, String nota, boolean enLinea, String orden) {
	}

	public static final Type<HalladosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "hallados"));
	public static final StreamCodec<FriendlyByteBuf, HalladosPayload> STREAM_CODEC = StreamCodec.of(HalladosPayload::escribir, HalladosPayload::leer);

	private static void escribir(FriendlyByteBuf b, HalladosPayload p) {
		b.writeUtf(p.escrito);
		b.writeVarInt(p.mas);
		b.writeVarInt(p.filas.size());
		for (Fila f : p.filas) {
			b.writeUtf(f.nombre);
			b.writeUtf(f.nota);
			b.writeBoolean(f.enLinea);
			b.writeUtf(f.orden);
		}
	}

	private static HalladosPayload leer(FriendlyByteBuf b) {
		String escrito = b.readUtf();
		int mas = b.readVarInt();
		List<Fila> filas = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			filas.add(new Fila(b.readUtf(), b.readUtf(), b.readBoolean(), b.readUtf()));
		}
		return new HalladosPayload(escrito, mas, filas);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
