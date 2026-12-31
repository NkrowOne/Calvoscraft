package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Un clic en el panel de la mochila puesta. Solo dice dónde se ha pulsado: lo que pasa lo decide el servidor con lo que hay de verdad (juego/Mochila.java).
 *
 * @param donde un hueco de la mochila, desde 0, o una de las constantes
 */
public record MochilaClic(int donde, boolean derecho, boolean mayusculas) implements CustomPacketPayload {
	public static final int ESPALDA = -1, ORDENAR = -2, REPETIDOS = -3, RECOGER = -4;
	public static final Type<MochilaClic> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "mochila_clic"));
	public static final StreamCodec<FriendlyByteBuf, MochilaClic> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.INT, MochilaClic::donde, ByteBufCodecs.BOOL, MochilaClic::derecho, ByteBufCodecs.BOOL, MochilaClic::mayusculas, MochilaClic::new
	);

	@Override
	public Type<MochilaClic> type() {
		return TYPE;
	}
}
