package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Esqueleto;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que hace una criatura con esqueleto (ciudad/Animada), para que el cliente la mueva él mismo. Se envía al verla y cada vez que cambia algo.
 *
 * @param piezas las entidades que la forman, en el orden de su archivo
 * @param gesto cuál, o -1 @param vez cambia al empezar un gesto, aunque sea el mismo @param va en qué segundo está
 * @param mira a qué entidad, o -1 @param suma el último gesto añadido, como encajar un golpe, y en {@code sumas}, cuántos van
 */
public record EsqueletoPayload(String figura, int[] piezas, int gesto, int vez, float va, float ritmo, int mira, int suma, int sumas, float[] valores) implements CustomPacketPayload {
	/** Un modpack con otros esqueletos no conoce este canal: a su jugador se los mueve el servidor, como a quien no lo tiene. */
	public static final Type<EsqueletoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "esqueletos_" + Esqueleto.huella()));
	public static final StreamCodec<FriendlyByteBuf, EsqueletoPayload> STREAM_CODEC = StreamCodec.of(EsqueletoPayload::escribir, EsqueletoPayload::leer);

	private static void escribir(FriendlyByteBuf b, EsqueletoPayload p) {
		b.writeUtf(p.figura);
		b.writeVarIntArray(p.piezas);
		b.writeVarInt(p.gesto + 1);
		b.writeVarInt(p.vez);
		b.writeFloat(p.va);
		b.writeFloat(p.ritmo);
		b.writeVarInt(p.mira + 1);
		b.writeVarInt(p.suma + 1);
		b.writeVarInt(p.sumas);
		b.writeVarInt(p.valores.length);
		for (float v : p.valores) {
			b.writeFloat(v);
		}
	}

	private static EsqueletoPayload leer(FriendlyByteBuf b) {
		String figura = b.readUtf();
		int[] piezas = b.readVarIntArray();
		int gesto = b.readVarInt() - 1, vez = b.readVarInt();
		float va = b.readFloat(), ritmo = b.readFloat();
		int mira = b.readVarInt() - 1, suma = b.readVarInt() - 1, sumas = b.readVarInt();
		float[] valores = new float[Math.min(64, b.readVarInt())];
		for (int i = 0; i < valores.length; i++) {
			valores[i] = b.readFloat();
		}
		return new EsqueletoPayload(figura, piezas, gesto, vez, va, ritmo, mira, suma, sumas, valores);
	}

	@Override
	public Type<EsqueletoPayload> type() {
		return TYPE;
	}
}
