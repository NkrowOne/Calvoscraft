package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que se pide desde la ventana de la carrera de cerdos. Si puede hacerlo lo decide el servidor (juego/VentanaCarrera.java).
 *
 * @param que una de las constantes
 * @param cerdo y cuanto por quién apuesta y con qué ficha, cuando apuesta
 */
public record CarreraClic(int que, int cerdo, int cuanto) implements CustomPacketPayload {
	public static final int CIERRA = 0, APUESTA = 1;
	public static final Type<CarreraClic> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "carrera_clic"));
	public static final StreamCodec<FriendlyByteBuf, CarreraClic> STREAM_CODEC = StreamCodec.of((b, c) -> b.writeVarInt(c.que).writeVarInt(c.cerdo).writeVarInt(c.cuanto), b -> new CarreraClic(b.readVarInt(), b.readVarInt(), b.readVarInt()));

	@Override
	public Type<CarreraClic> type() {
		return TYPE;
	}
}
