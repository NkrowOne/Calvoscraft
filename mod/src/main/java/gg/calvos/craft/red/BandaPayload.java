package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Quienes están tocando una canción entre varios y por dónde va (juego/Juntos), para oírla y para unirse (cliente/Banda).
 *
 * @param cual la canción, de juego/Conjunta
 * @param va por dónde va al salir de aquí, en milésimas
 * @param tarda lo que tarda un mensaje en ir y volver a quien lo recibe, en milésimas
 * @param musicos ninguno, si ha acabado
 */
public record BandaPayload(int banda, int cual, int va, int tarda, List<Uno> musicos) implements CustomPacketPayload {
	/** @param quien su entidad; @param tema su parte, de juego/Tema; @param entra desde qué momento la lleva, en milésimas; @param bien si ahora mismo acierta; @param tanto lo que lleva acertado, de 0 a 100 */
	public record Uno(int quien, String nombre, String instrumento, int tema, int entra, boolean bien, int tanto) {
	}

	public static final Type<BandaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "banda"));
	public static final StreamCodec<FriendlyByteBuf, BandaPayload> STREAM_CODEC = StreamCodec.of(BandaPayload::escribir, BandaPayload::leer);

	private static void escribir(FriendlyByteBuf b, BandaPayload p) {
		b.writeVarInt(p.banda);
		b.writeVarInt(p.cual);
		b.writeVarInt(p.va);
		b.writeVarInt(p.tarda);
		b.writeVarInt(p.musicos.size());
		for (Uno u : p.musicos) {
			b.writeVarInt(u.quien);
			b.writeUtf(u.nombre);
			b.writeUtf(u.instrumento);
			b.writeVarInt(u.tema);
			b.writeVarInt(u.entra);
			b.writeVarInt(JuntosPayload.acierta(u.bien, u.tanto));
		}
	}

	private static BandaPayload leer(FriendlyByteBuf b) {
		int banda = b.readVarInt(), cual = b.readVarInt(), va = b.readVarInt(), tarda = b.readVarInt();
		List<Uno> l = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			int quien = b.readVarInt();
			String nombre = b.readUtf(), instrumento = b.readUtf();
			int tema = b.readVarInt(), entra = b.readVarInt(), acierta = b.readVarInt();
			l.add(new Uno(quien, nombre, instrumento, tema, entra, (acierta & 1) == 1, acierta >> 1));
		}
		return new BandaPayload(banda, cual, va, tarda, List.copyOf(l));
	}

	@Override
	public Type<BandaPayload> type() {
		return TYPE;
	}
}
