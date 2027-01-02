package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Cómo está una mesa de Veintiuna, para quien tiene su ventana abierta (cliente/VeintiunaPropia.java).
 *
 * @param que una de las constantes
 * @param fase la de juego/Veintiuna.java, por su orden; @param tics los que quedan para apostar o para decidir
 * @param puede lo que puede hacer ahora mismo: APOSTAR, DECIDIR y DOBLAR, sumados
 * @param crupier cómo se llama, y frase, lo que dice
 * @param aviso por qué no se ha hecho lo último que pidió, o vacío
 * @param casa las cartas del crupier que hay en la mesa
 */
public record VeintiunaPayload(int que, int fase, int tics, int puede, int saldo, String crupier, String frase, String aviso, List<Integer> casa, List<Puesto> mesa) implements CustomPacketPayload {
	/** Abrir la ventana, ponerla al día y cerrarla. */
	public static final int ABRE = 0, SIGUE = 1, CIERRA = 2;
	public static final int LIBRE = 0, APUESTAS = 1, REPARTO = 2, TURNO = 3, CRUPIER = 4, RESULTADO = 5;
	public static final int APOSTAR = 1, DECIDIR = 2, DOBLAR = 4;

	private static final StreamCodec<FriendlyByteBuf, List<Integer>> CARTAS = ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list());

	/** Quien juega esta ronda. @param hecho si ya no pide más. @param recibe lo que se lleva, contando su apuesta, o -1 mientras no se sepa */
	public record Puesto(int sitio, UUID id, String nombre, int apuesta, boolean hecho, int recibe, List<Integer> cartas) {
		private static final StreamCodec<FriendlyByteBuf, Puesto> STREAM_CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.sitio).writeUUID(p.id).writeUtf(p.nombre).writeVarInt(p.apuesta).writeBoolean(p.hecho);
			b.writeVarInt(p.recibe + 1);
			CARTAS.encode(b, p.cartas);
		}, b -> new Puesto(b.readVarInt(), b.readUUID(), b.readUtf(), b.readVarInt(), b.readBoolean(), b.readVarInt() - 1, CARTAS.decode(b)));
	}

	private static final StreamCodec<FriendlyByteBuf, List<Puesto>> TODOS = Puesto.STREAM_CODEC.apply(ByteBufCodecs.list());

	public static final Type<VeintiunaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "veintiuna"));
	public static final StreamCodec<FriendlyByteBuf, VeintiunaPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		b.writeVarInt(p.que).writeVarInt(p.fase).writeVarInt(p.tics).writeVarInt(p.puede).writeVarInt(p.saldo);
		b.writeUtf(p.crupier).writeUtf(p.frase).writeUtf(p.aviso);
		CARTAS.encode(b, p.casa);
		TODOS.encode(b, p.mesa);
	}, b -> new VeintiunaPayload(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readUtf(), CARTAS.decode(b), TODOS.decode(b)));

	@Override
	public Type<VeintiunaPayload> type() {
		return TYPE;
	}
}
