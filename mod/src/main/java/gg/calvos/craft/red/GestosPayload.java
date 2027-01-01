package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que hace alguien con su instrumento, con el momento exacto de cada cosa: así, a quien escucha le suena con el mismo ritmo aunque los mensajes no lleguen a la vez.
 * El juego de quien toca se lo cuenta al servidor, y este a quienes están cerca. Vacío, manda callar.
 *
 * @param quien su número de entidad; al enviarlo al servidor no se usa, y tampoco el volumen
 * @param reloj las milésimas del reloj de quien toca al salir el mensaje
 */
public record GestosPayload(int quien, String instrumento, float volumen, int reloj, List<Gesto> gestos) implements CustomPacketPayload {
	public static final Type<GestosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "gestos"));
	/** Los gestos que caben en un mensaje, y desde hace cuántas milésimas como mucho. */
	public static final int CABEN = 48, HACE = 2000;

	/**
	 * @param hace cuántas milésimas antes de salir el mensaje
	 * @param que uno de {@link gg.calvos.craft.juego.Timbre}; @param n la nota, como en MIDI
	 * @param fuerza de 0 a 127; @param dobla cuánto se sube o se baja la nota, en centésimas de semitono
	 */
	public record Gesto(int hace, byte que, byte n, byte fuerza, byte dobla) {
	}

	public static final StreamCodec<FriendlyByteBuf, GestosPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		b.writeVarInt(p.quien);
		b.writeUtf(p.instrumento, 32);
		b.writeFloat(p.volumen);
		b.writeInt(p.reloj);
		b.writeVarInt(p.gestos.size());
		for (Gesto g : p.gestos) {
			b.writeVarInt(g.hace);
			b.writeByte(g.que);
			b.writeByte(g.n);
			b.writeByte(g.fuerza);
			b.writeByte(g.dobla);
		}
	}, b -> {
		int quien = b.readVarInt();
		String instrumento = b.readUtf(32);
		float volumen = b.readFloat();
		int reloj = b.readInt(), n = b.readVarInt();
		if (n < 0 || n > CABEN) {
			throw new IllegalArgumentException("Demasiados gestos: " + n);
		}
		List<Gesto> gestos = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			gestos.add(new Gesto(Math.clamp(b.readVarInt(), 0, HACE), b.readByte(), b.readByte(), b.readByte(), b.readByte()));
		}
		return new GestosPayload(quien, instrumento, volumen, reloj, List.copyOf(gestos));
	});

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
