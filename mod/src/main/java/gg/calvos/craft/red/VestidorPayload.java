package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Las auras y los títulos del jugador, para elegirlos sin salir del inventario (cliente/PanelVestidor.java).
 *
 * @param dice lo que se contesta a su último clic, o vacío
 */
public record VestidorPayload(String dice, List<Pieza> auras, List<Pieza> titulos) implements CustomPacketPayload {
	/**
	 * @param color el de sus letras; @param que cómo se consigue o para qué sirve; @param pie en qué punto está, en dos o tres palabras
	 * @param estado 0, no la tiene; 1, la tiene; 2, la lleva puesta
	 */
	public record Pieza(String clave, String nombre, int color, String que, String pie, int estado) {
		static final StreamCodec<FriendlyByteBuf, Pieza> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Pieza::clave, ByteBufCodecs.STRING_UTF8, Pieza::nombre, ByteBufCodecs.INT, Pieza::color,
			ByteBufCodecs.STRING_UTF8, Pieza::que, ByteBufCodecs.STRING_UTF8, Pieza::pie, ByteBufCodecs.VAR_INT, Pieza::estado, Pieza::new
		);

		public boolean suya() {
			return this.estado > 0;
		}

		public boolean puesta() {
			return this.estado == 2;
		}
	}

	/** La clave del título de su rango de vecino: va siempre, aunque aún no tenga ninguno, y dice en «que» lo que falta para el siguiente. */
	public static final String RANGO = "titulo/rango";
	public static final VestidorPayload NADA = new VestidorPayload("", List.of(), List.of());
	public static final Type<VestidorPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "vestidor"));
	public static final StreamCodec<FriendlyByteBuf, VestidorPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, VestidorPayload::dice, Pieza.STREAM_CODEC.apply(ByteBufCodecs.list()), VestidorPayload::auras, Pieza.STREAM_CODEC.apply(ByteBufCodecs.list()), VestidorPayload::titulos, VestidorPayload::new
	);

	@Override
	public Type<VestidorPayload> type() {
		return TYPE;
	}
}
