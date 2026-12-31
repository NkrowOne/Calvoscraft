package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Dónde están las tumbas de este jugador, de la más reciente a la más antigua. Cada uno recibe solo las suyas. */
public record TumbasPayload(List<Tumba> tumbas) implements CustomPacketPayload {
	/** @param abierta ya no está protegida: puede abrirla cualquiera */
	public record Tumba(GlobalPos sitio, boolean abierta) {
		private static final StreamCodec<RegistryFriendlyByteBuf, Tumba> CODEC = StreamCodec.composite(GlobalPos.STREAM_CODEC, Tumba::sitio, ByteBufCodecs.BOOL, Tumba::abierta, Tumba::new);
	}

	public static final Type<TumbasPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "tumbas"));
	public static final StreamCodec<RegistryFriendlyByteBuf, TumbasPayload> STREAM_CODEC = StreamCodec.composite(
		Tumba.CODEC.apply(ByteBufCodecs.list(16)), TumbasPayload::tumbas, TumbasPayload::new);

	@Override
	public Type<TumbasPayload> type() {
		return TYPE;
	}
}
