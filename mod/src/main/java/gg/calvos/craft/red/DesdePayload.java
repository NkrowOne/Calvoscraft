package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * La orden que manda un botón de una pantalla de su propio juego. El servidor la cumple igual que si la escribiera, pero así sabe desde dónde se pidió,
 * y el «Volver» de la ventana que abra regresa a esa pantalla (juego/Camino).
 *
 * @param pantalla la que es, como en PantallaPayload
 */
public record DesdePayload(int pantalla, String orden) implements CustomPacketPayload {
	public static final Type<DesdePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "desde"));
	public static final StreamCodec<FriendlyByteBuf, DesdePayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, DesdePayload::pantalla, ByteBufCodecs.stringUtf8(256), DesdePayload::orden, DesdePayload::new
	);

	@Override
	public Type<DesdePayload> type() {
		return TYPE;
	}
}
