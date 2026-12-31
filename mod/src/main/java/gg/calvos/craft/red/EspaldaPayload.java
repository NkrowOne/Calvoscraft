package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Lo que lleva a la espalda cada jugador conectado (juego/Feria.java), para quien lleva el modpack: lo dibuja cliente/Espalda.java. */
public record EspaldaPayload(Map<UUID, String> quienes) implements CustomPacketPayload {
	public static final Type<EspaldaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "espalda"));
	public static final StreamCodec<FriendlyByteBuf, EspaldaPayload> STREAM_CODEC = StreamCodec.of(EspaldaPayload::escribir, EspaldaPayload::leer);

	private static void escribir(FriendlyByteBuf b, EspaldaPayload p) {
		b.writeVarInt(p.quienes.size());
		p.quienes.forEach((id, que) -> {
			b.writeUUID(id);
			b.writeUtf(que, 32);
		});
	}

	private static EspaldaPayload leer(FriendlyByteBuf b) {
		Map<UUID, String> m = new HashMap<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			m.put(b.readUUID(), b.readUtf(32));
		}
		return new EspaldaPayload(m);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
