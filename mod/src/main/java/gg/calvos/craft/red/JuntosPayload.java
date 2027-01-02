package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que hace alguien que toca entre varios (juego/Juntos, cliente/Banda): lo pide su juego y lo que acierta se reparte a los de alrededor.
 *
 * @param que UNIRSE, PARTE o ACIERTA
 * @param banda cuál de las que están tocando
 * @param quien la entidad de quien lo hace; al servidor, 0
 * @param valor al unirse y al cambiar de parte, la canción de juego/Tema que quiere; al acertar, {@link #acierta}
 */
public record JuntosPayload(byte que, int banda, int quien, int valor) implements CustomPacketPayload {
	/** Se une a la banda, pasa a otra parte, o empieza a acertar o a fallar. */
	public static final byte UNIRSE = 0, PARTE = 1, ACIERTA = 2;

	public static final Type<JuntosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "juntos"));
	public static final StreamCodec<FriendlyByteBuf, JuntosPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		b.writeByte(p.que);
		b.writeVarInt(p.banda);
		b.writeVarInt(p.quien);
		b.writeVarInt(p.valor);
	}, b -> new JuntosPayload(b.readByte(), b.readVarInt(), b.readVarInt(), b.readVarInt()));

	/** @param bien si ahora mismo suena; @param tanto lo que lleva acertado, de 0 a 100 */
	public static int acierta(boolean bien, int tanto) {
		return tanto << 1 | (bien ? 1 : 0);
	}

	public boolean bien() {
		return (this.valor & 1) == 1;
	}

	public int tanto() {
		return Math.clamp(this.valor >> 1, 0, 100);
	}

	@Override
	public Type<JuntosPayload> type() {
		return TYPE;
	}
}
