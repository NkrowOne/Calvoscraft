package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que se hace en la ventana del aparato pirata. Si acierta lo decide el servidor (juego/Pirateo.java).
 *
 * @param que una de las constantes
 * @param cual el botón, de 0 a 3, cuando pulsa uno. Cuando para la luz, los tics que llevaba corriendo en su pantalla
 */
public record PirateoClic(int que, int cual) implements CustomPacketPayload {
	public static final int CIERRA = 0, EMPIEZA = 1, PULSA = 2, PARA = 3;
	public static final Type<PirateoClic> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "pirateo_clic"));
	public static final StreamCodec<FriendlyByteBuf, PirateoClic> STREAM_CODEC = StreamCodec.of((b, c) -> b.writeVarInt(c.que).writeVarInt(c.cual), b -> new PirateoClic(b.readVarInt(), b.readVarInt()));

	@Override
	public Type<PirateoClic> type() {
		return TYPE;
	}
}
