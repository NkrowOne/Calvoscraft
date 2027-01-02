package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * La skin de alguien que juega en Bedrock, ya con la forma de las de Java (juego/PielesBedrock).
 *
 * @param fina si es la de brazos estrechos
 * @param png  vacío si vuelve a valer la de su perfil
 */
public record PielPayload(UUID quien, boolean fina, byte[] png) implements CustomPacketPayload {
	public static final Type<PielPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "piel"));
	public static final StreamCodec<FriendlyByteBuf, PielPayload> STREAM_CODEC = StreamCodec.composite(
		UUIDUtil.STREAM_CODEC, PielPayload::quien, ByteBufCodecs.BOOL, PielPayload::fina, ByteBufCodecs.byteArray(200_000), PielPayload::png, PielPayload::new
	);

	@Override
	public Type<PielPayload> type() {
		return TYPE;
	}
}
