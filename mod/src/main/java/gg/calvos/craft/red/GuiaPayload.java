package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Adónde va la flecha de la línea superior, para señalarlo en el minimapa (juego/Indicacion).
 *
 * @param icono su dibujo, en textures/gui/guia; vacío, no hay que ir a ningún sitio
 * @param lejos si x y z no son un punto del mundo, sino solo la dirección
 */
public record GuiaPayload(String icono, boolean lejos, int x, int z) implements CustomPacketPayload {
	public static final GuiaPayload NADA = new GuiaPayload("", false, 0, 0);
	public static final Type<GuiaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "guia"));
	public static final StreamCodec<FriendlyByteBuf, GuiaPayload> STREAM_CODEC = StreamCodec.of(GuiaPayload::escribir, GuiaPayload::leer);

	private static void escribir(FriendlyByteBuf b, GuiaPayload p) {
		b.writeUtf(p.icono);
		if (!p.icono.isEmpty()) {
			b.writeBoolean(p.lejos);
			b.writeVarInt(p.x);
			b.writeVarInt(p.z);
		}
	}

	private static GuiaPayload leer(FriendlyByteBuf b) {
		String icono = b.readUtf();
		return icono.isEmpty() ? NADA : new GuiaPayload(icono, b.readBoolean(), b.readVarInt(), b.readVarInt());
	}

	@Override
	public Type<GuiaPayload> type() {
		return TYPE;
	}
}
