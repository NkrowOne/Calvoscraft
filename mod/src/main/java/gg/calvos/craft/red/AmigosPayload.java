package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Dónde están los amigos de quien lo recibe, para sus mapas (cliente/AmigosEnElMapa.java). */
public record AmigosPayload(List<Amigo> amigos) implements CustomPacketPayload {
	public record Amigo(UUID id, ResourceKey<Level> mundo, int x, int y, int z) {
	}

	public static final Type<AmigosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "amigos"));
	public static final StreamCodec<FriendlyByteBuf, AmigosPayload> STREAM_CODEC = StreamCodec.of(AmigosPayload::escribir, AmigosPayload::leer);

	private static void escribir(FriendlyByteBuf b, AmigosPayload p) {
		b.writeVarInt(p.amigos.size());
		for (Amigo a : p.amigos) {
			b.writeUUID(a.id);
			b.writeResourceKey(a.mundo);
			b.writeInt(a.x);
			b.writeInt(a.y);
			b.writeInt(a.z);
		}
	}

	private static AmigosPayload leer(FriendlyByteBuf b) {
		List<Amigo> amigos = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			amigos.add(new Amigo(b.readUUID(), b.readResourceKey(Registries.DIMENSION), b.readInt(), b.readInt(), b.readInt()));
		}
		return new AmigosPayload(amigos);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
