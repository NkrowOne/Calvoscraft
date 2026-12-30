package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** El juego de este jugador ya ilumina solo con lo que se lleva en la mano (LambDynamicLights): ver juego/Luz. Basta con anunciar el canal; por él no viaja nada. */
public record LuzPropia() implements CustomPacketPayload {
	public static final Type<LuzPropia> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "luz"));
	public static final StreamCodec<RegistryFriendlyByteBuf, LuzPropia> STREAM_CODEC = StreamCodec.unit(new LuzPropia());

	@Override
	public Type<LuzPropia> type() {
		return TYPE;
	}
}
