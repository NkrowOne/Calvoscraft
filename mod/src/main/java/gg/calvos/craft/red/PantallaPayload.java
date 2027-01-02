package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Vuelve a la pantalla de su juego desde la que abrió la ventana del servidor.
 *
 * @param cual la que dijo en DesdePayload
 */
public record PantallaPayload(int cual) implements CustomPacketPayload {
	public static final Type<PantallaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "pantalla"));
	public static final StreamCodec<FriendlyByteBuf, PantallaPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PantallaPayload::cual, PantallaPayload::new);

	@Override
	public Type<PantallaPayload> type() {
		return TYPE;
	}
}
