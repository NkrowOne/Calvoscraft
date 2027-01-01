package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Los permisos para construir, para el panel del mapa. Van aparte de GentePayload, que también reciben los modpacks anteriores.
 *
 * @param dados quiénes construyen en las parcelas y en las bases de quien lo recibe
 * @param tenidos los amigos en cuyas parcelas y bases construye quien lo recibe
 */
public record PermisosPayload(Set<UUID> dados, Set<UUID> tenidos) implements CustomPacketPayload {
	public static final Type<PermisosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "permisos"));
	public static final StreamCodec<FriendlyByteBuf, PermisosPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		lista(b, p.dados);
		lista(b, p.tenidos);
	}, b -> new PermisosPayload(lista(b), lista(b)));

	private static void lista(FriendlyByteBuf b, Set<UUID> l) {
		b.writeVarInt(l.size());
		l.forEach(b::writeUUID);
	}

	private static Set<UUID> lista(FriendlyByteBuf b) {
		Set<UUID> l = new HashSet<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			l.add(b.readUUID());
		}
		return l;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
