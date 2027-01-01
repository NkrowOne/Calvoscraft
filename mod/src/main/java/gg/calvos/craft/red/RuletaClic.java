package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Tapete;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que se pide desde la ventana de la ruleta. Si puede apostar eso lo decide el servidor (juego/VentanaRuleta.java).
 *
 * @param pone lo que apuesta en cada casilla del {@link Tapete}, o null si ha cerrado la ventana
 */
public record RuletaClic(int[] pone) implements CustomPacketPayload {
	public static final Type<RuletaClic> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ruleta_clic"));
	public static final StreamCodec<FriendlyByteBuf, RuletaClic> STREAM_CODEC = StreamCodec.of((b, c) -> {
		b.writeBoolean(c.pone != null);
		if (c.pone != null) {
			RuletaPayload.apuntar(b, c.pone);
		}
	}, b -> new RuletaClic(b.readBoolean() ? RuletaPayload.apuntadas(b) : null));

	@Override
	public Type<RuletaClic> type() {
		return TYPE;
	}
}
