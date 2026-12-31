package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Un sitio del mapa que se envía a un amigo, y el mismo sitio cuando le llega (juego/Amigos.java). No pasa por el chat.
 *
 * @param quien al enviarlo, el amigo, o null si es para todos; al recibirlo, quien lo envía
 * @param de el nombre de quien lo envía; vacío al enviarlo
 * @param y {@link #SIN_ALTURA} si no se sabe
 * @param guia al recibirlo, si hay que empezar a guiar hasta él
 */
public record SitioPayload(UUID quien, String de, String nombre, ResourceKey<Level> mundo, int x, int y, int z, boolean guia) implements CustomPacketPayload {
	public static final int SIN_ALTURA = 32767, LARGO = 64;
	public static final Type<SitioPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "sitio"));
	public static final StreamCodec<FriendlyByteBuf, SitioPayload> STREAM_CODEC = StreamCodec.of(SitioPayload::escribir, SitioPayload::leer);

	private static void escribir(FriendlyByteBuf b, SitioPayload p) {
		b.writeBoolean(p.quien != null);
		if (p.quien != null) {
			b.writeUUID(p.quien);
		}
		b.writeUtf(p.de, LARGO);
		b.writeUtf(p.nombre, LARGO);
		b.writeResourceKey(p.mundo);
		b.writeInt(p.x);
		b.writeInt(p.y);
		b.writeInt(p.z);
		b.writeBoolean(p.guia);
	}

	private static SitioPayload leer(FriendlyByteBuf b) {
		return new SitioPayload(b.readBoolean() ? b.readUUID() : null, b.readUtf(LARGO), b.readUtf(LARGO), b.readResourceKey(Registries.DIMENSION), b.readInt(), b.readInt(), b.readInt(), b.readBoolean());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
