package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * La mochila que el jugador lleva puesta, para enseñarla junto a su inventario (cliente/PanelMochila.java).
 *
 * @param puede si ahora puede usarla: en combate, en un juego o creando en su parcela, no
 * @param mochila vacía si no lleva ninguna
 * @param dentro un elemento por hueco
 * @param recoge 0, no tiene la mejora; 1, la tiene en pausa; 2, activa
 */
public record MochilaPayload(boolean puede, ItemStack mochila, List<ItemStack> dentro, int tela, int recoge) implements CustomPacketPayload {
	public static final MochilaPayload NADA = new MochilaPayload(false, ItemStack.EMPTY, List.of(), 0, 0);
	public static final Type<MochilaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "mochila"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MochilaPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, MochilaPayload::puede, ItemStack.OPTIONAL_STREAM_CODEC, MochilaPayload::mochila, ItemStack.OPTIONAL_LIST_STREAM_CODEC, MochilaPayload::dentro,
		ByteBufCodecs.INT, MochilaPayload::tela, ByteBufCodecs.VAR_INT, MochilaPayload::recoge, MochilaPayload::new
	);

	@Override
	public Type<MochilaPayload> type() {
		return TYPE;
	}
}
