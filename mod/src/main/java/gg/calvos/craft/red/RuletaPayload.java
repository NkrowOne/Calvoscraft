package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Tapete;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Cómo está la mesa de la ruleta, para quien tiene su ventana abierta (cliente/RuletaPropia.java).
 *
 * @param que una de las constantes
 * @param fase una de las constantes; @param tics los que quedan para apostar o, después, los que han pasado desde que empezó la fase
 * @param numero el que va a salir o acaba de salir, o -1
 * @param crupier cómo se llama, y frase, lo que dice
 * @param aviso por qué no se ha hecho lo último que pidió, o vacío
 * @param salidos los últimos números, el más reciente delante
 * @param puestas lo que ya ha pagado en esta tirada, por casilla del {@link Tapete}, y ultimas, lo de la última vez
 */
public record RuletaPayload(int que, int fase, int tics, int numero, int saldo, String crupier, String frase, String aviso, List<Integer> salidos, int[] puestas, int[] ultimas, List<Alguien> mesa) implements CustomPacketPayload {
	/** Abrir la ventana, ponerla al día, lo mismo tras aceptar su apuesta, y cerrarla. */
	public static final int ABRE = 0, SIGUE = 1, HECHO = 2, CIERRA = 3;
	public static final int LIBRE = 0, APUESTAS = 1, GIRA = 2, RESULTADO = 3;

	/** Quien ha apostado en esta tirada. @param recibe lo que se lleva, cuando ya ha salido el número */
	public record Alguien(UUID id, String nombre, int pone, int recibe) {
		static final StreamCodec<FriendlyByteBuf, Alguien> STREAM_CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Alguien::id, ByteBufCodecs.STRING_UTF8, Alguien::nombre, ByteBufCodecs.VAR_INT, Alguien::pone, ByteBufCodecs.VAR_INT, Alguien::recibe, Alguien::new);
	}

	private static final StreamCodec<FriendlyByteBuf, List<Integer>> NUMEROS = ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list());
	private static final StreamCodec<FriendlyByteBuf, List<Alguien>> TODOS = Alguien.STREAM_CODEC.apply(ByteBufCodecs.list());

	public static final Type<RuletaPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "ruleta"));
	public static final StreamCodec<FriendlyByteBuf, RuletaPayload> STREAM_CODEC = StreamCodec.of(RuletaPayload::escribir, RuletaPayload::leer);

	private static void escribir(FriendlyByteBuf b, RuletaPayload p) {
		b.writeVarInt(p.que).writeVarInt(p.fase).writeVarInt(p.tics).writeVarInt(p.numero + 1).writeVarInt(p.saldo);
		b.writeUtf(p.crupier).writeUtf(p.frase).writeUtf(p.aviso);
		NUMEROS.encode(b, p.salidos);
		apuntar(b, p.puestas);
		apuntar(b, p.ultimas);
		TODOS.encode(b, p.mesa);
	}

	private static RuletaPayload leer(FriendlyByteBuf b) {
		return new RuletaPayload(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt() - 1, b.readVarInt(), b.readUtf(), b.readUtf(), b.readUtf(), NUMEROS.decode(b), apuntadas(b), apuntadas(b), TODOS.decode(b));
	}

	/** Solo las casillas que llevan algo. */
	static void apuntar(FriendlyByteBuf b, int[] pone) {
		b.writeVarInt((int) IntStream.of(pone).filter(v -> v > 0).count());
		for (int c = 0; c < pone.length; c++) {
			if (pone[c] > 0) {
				b.writeVarInt(c).writeVarInt(pone[c]);
			}
		}
	}

	/** Lo que no sea una casilla no cuenta. */
	static int[] apuntadas(FriendlyByteBuf b) {
		int[] pone = new int[Tapete.CASILLAS];
		for (int n = Math.min(b.readVarInt(), pone.length); n > 0; n--) {
			int c = b.readVarInt(), cuanto = b.readVarInt();
			if (c >= 0 && c < pone.length) {
				pone[c] = cuanto;
			}
		}
		return pone;
	}

	@Override
	public Type<RuletaPayload> type() {
		return TYPE;
	}
}
