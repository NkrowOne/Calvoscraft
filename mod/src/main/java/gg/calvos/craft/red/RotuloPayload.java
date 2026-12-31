package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * El rótulo de los juegos (cliente/Rotulos), en lugar de los títulos de Minecraft. Los textos llevan los códigos de color de Texto.
 *
 * @param figura la miniatura de textures/gui/titulo
 * @param nombre el del juego, en la pestaña
 * @param entra los tics que tarda en aparecer; después, los que dura y los que tarda en irse
 */
public record RotuloPayload(String figura, String nombre, String titulo, String debajo, int entra, int dura, int sale) implements CustomPacketPayload {
	public static final Type<RotuloPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rotulo"));
	public static final StreamCodec<FriendlyByteBuf, RotuloPayload> STREAM_CODEC = StreamCodec.of(RotuloPayload::escribir, RotuloPayload::leer);

	private static void escribir(FriendlyByteBuf b, RotuloPayload r) {
		b.writeUtf(r.figura);
		b.writeUtf(r.nombre);
		b.writeUtf(r.titulo);
		b.writeUtf(r.debajo);
		b.writeVarInt(r.entra);
		b.writeVarInt(r.dura);
		b.writeVarInt(r.sale);
	}

	private static RotuloPayload leer(FriendlyByteBuf b) {
		return new RotuloPayload(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
