package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Un aura o un título elegido en el inventario. Solo dice cuál se ha pulsado: si lo tiene y qué pasa lo decide el servidor (juego/Vestidor.java).
 *
 * @param que una de las constantes; con MIRAR, solo pide las listas al día
 */
public record VestidorClic(int que, String clave) implements CustomPacketPayload {
	public static final int AURA = 0, TITULO = 1, MIRAR = 2;
	public static final Type<VestidorClic> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "vestidor_clic"));
	public static final StreamCodec<FriendlyByteBuf, VestidorClic> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, VestidorClic::que, ByteBufCodecs.stringUtf8(64), VestidorClic::clave, VestidorClic::new
	);

	@Override
	public Type<VestidorClic> type() {
		return TYPE;
	}
}
