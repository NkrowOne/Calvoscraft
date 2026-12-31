package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Las bases de este jugador que están atacando o pirateando ahora mismo; vacío, ninguna. Solo lo recibe su dueño (juego/Asedio). */
public record AsedioPayload(List<Alarma> alarmas) implements CustomPacketPayload {
	/** De menos a más grave: las torretas disparan a alguien, están con la prueba o ya la han superado y pueden robar. */
	public enum Que {
		INTRUSO, PIRATEO, ABIERTA
	}

	/**
	 * @param sitio el Centinela, siempre en el mundo principal
	 * @param base «Mi base» o «Base 2»
	 * @param quedan los tics que le quedan y, en {@code dura}, los que tenía; 0 si no se sabe
	 * @param robadas las pilas que ya se han llevado
	 */
	public record Alarma(BlockPos sitio, String base, Que que, String quien, int quedan, int dura, int robadas) {
	}

	public static final Type<AsedioPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "asedio"));
	public static final StreamCodec<FriendlyByteBuf, AsedioPayload> STREAM_CODEC = StreamCodec.of(AsedioPayload::escribir, AsedioPayload::leer);

	private static void escribir(FriendlyByteBuf b, AsedioPayload p) {
		b.writeVarInt(p.alarmas.size());
		for (Alarma a : p.alarmas) {
			b.writeBlockPos(a.sitio);
			b.writeUtf(a.base);
			b.writeEnum(a.que);
			b.writeUtf(a.quien);
			b.writeVarInt(a.quedan);
			b.writeVarInt(a.dura);
			b.writeVarInt(a.robadas);
		}
	}

	private static AsedioPayload leer(FriendlyByteBuf b) {
		List<Alarma> l = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			l.add(new Alarma(b.readBlockPos(), b.readUtf(), b.readEnum(Que.class), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
		}
		return new AsedioPayload(l);
	}

	@Override
	public Type<AsedioPayload> type() {
		return TYPE;
	}
}
