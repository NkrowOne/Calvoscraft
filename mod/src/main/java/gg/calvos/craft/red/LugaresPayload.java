package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Los lugares del servidor que le interesan a quien lo recibe, para su mapa (cliente/MapaPropio.java). @param casas cuántas puede guardar, o 0 si no tiene límite */
public record LugaresPayload(List<Lugar> lugares, int casas) implements CustomPacketPayload {
	/** @param figura su dibujo (textures/gui/titulo); @param orden el comando con el que se viaja allí, sin la barra, o vacío si solo se puede ir andando */
	public record Lugar(String figura, String nombre, ResourceKey<Level> mundo, int x, int y, int z, String orden) {
	}

	public static final Type<LugaresPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "lugares"));
	public static final StreamCodec<FriendlyByteBuf, LugaresPayload> STREAM_CODEC = StreamCodec.of(LugaresPayload::escribir, LugaresPayload::leer);

	private static void escribir(FriendlyByteBuf b, LugaresPayload p) {
		b.writeVarInt(p.lugares.size());
		for (Lugar l : p.lugares) {
			b.writeUtf(l.figura);
			b.writeUtf(l.nombre);
			b.writeResourceKey(l.mundo);
			b.writeInt(l.x);
			b.writeInt(l.y);
			b.writeInt(l.z);
			b.writeUtf(l.orden);
		}
		b.writeVarInt(p.casas);
	}

	private static LugaresPayload leer(FriendlyByteBuf b) {
		List<Lugar> lugares = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			lugares.add(new Lugar(b.readUtf(), b.readUtf(), b.readResourceKey(Registries.DIMENSION), b.readInt(), b.readInt(), b.readInt(), b.readUtf()));
		}
		return new LugaresPayload(lugares, b.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
