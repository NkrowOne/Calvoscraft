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

	/** En el minimapa, sobre el mundo y en la barra de localización, ni los que están al lado ni los que están muy lejos, en bloques (pedido por el dueño el 2-1-2027). */
	private static final int CERCA = 100, LEJOS = 1000;
	/** Lo que hay que adentrarse para volver a salir: sin esto, la cara parpadearía al andar junto al límite. */
	private static final int VUELVE_CERCA = 10, VUELVE_LEJOS = 50;

	/** @param salia si se le veía antes, o null si acaba de aparecer */
	public static boolean aMediaDistancia(double d, Boolean salia) {
		boolean vuelve = salia != null && !salia;
		return d > CERCA + (vuelve ? VUELVE_CERCA : 0) && d <= LEJOS - (vuelve ? VUELVE_LEJOS : 0);
	}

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
