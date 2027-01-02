package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que se pide desde la ventana de la Veintiuna. Si puede hacerlo lo decide el servidor (juego/VentanaVeintiuna.java).
 *
 * @param que una de las constantes
 * @param cuanto lo que apuesta, cuando apuesta
 */
public record VeintiunaClic(int que, int cuanto) implements CustomPacketPayload {
	public static final int CIERRA = 0, APUESTA = 1, PIDE = 2, PLANTA = 3, DOBLA = 4;
	public static final Type<VeintiunaClic> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "veintiuna_clic"));
	public static final StreamCodec<FriendlyByteBuf, VeintiunaClic> STREAM_CODEC = StreamCodec.of((b, c) -> b.writeVarInt(c.que).writeVarInt(c.cuanto), b -> new VeintiunaClic(b.readVarInt(), b.readVarInt()));

	@Override
	public Type<VeintiunaClic> type() {
		return TYPE;
	}
}
