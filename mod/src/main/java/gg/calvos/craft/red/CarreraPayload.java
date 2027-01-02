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
 * Cómo está la carrera de cerdos, para quien tiene abierta su ventana (cliente/CarreraPropia.java).
 *
 * @param que una de las constantes
 * @param fase la de juego/CarreraCerdos.java, por su orden; @param tics los que faltan para que salgan
 * @param frase lo que se cuenta, y aviso, por qué no se ha hecho lo último que pidió, o vacío
 * @param cerdos los que corren y lo que paga cada uno en la próxima carrera. Mientras corren no cambia nada de eso y va vacío, como pista
 * @param va por dónde va cada uno, en milésimas de lo que hay hasta la meta, y orden, los cerdos de primero a último
 * @param ultimos los últimos en ganar, el más reciente primero
 * @param pista dónde está lo que hay en el camino, en milésimas: la vuelta, dónde empieza y acaba cada charco, y las vallas
 * @param mia el cerdo por el que ha apostado, cuánto y lo que recibe (-1 mientras no se sepa), o vacío. Al acabar, lo de la carrera que acaba
 */
public record CarreraPayload(int que, int fase, int tics, int saldo, String frase, String aviso, List<Cerdo> cerdos, List<Integer> va, List<Integer> orden, List<Integer> ultimos, List<Integer> pista, List<Integer> mia, List<Alguien> apuestas) implements CustomPacketPayload {
	/** Abrir la ventana, ponerla al día, contar cómo ha acabado la carrera y cerrarla. */
	public static final int ABRE = 0, SIGUE = 1, ACABA = 2, CIERRA = 3;
	public static final int LIBRE = 0, APUESTAS = 1, SALIDA = 2, CARRERA = 3, RESULTADO = 4;
	/** Cuántos tics antes de la salida se cierran las apuestas y cada cuántos se cuenta por dónde van. */
	public static final int CIERRE = 100, PASO = 4;
	/** En {@link #pista}: la vuelta y los dos charcos van delante de las vallas. */
	public static final int VALLAS = 5;

	private static final StreamCodec<FriendlyByteBuf, List<Integer>> NUMEROS = ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list());

	/** @param paga lo que se recibe por cada moneda, contando la apuesta. @param gana cuántas carreras gana de cada mil */
	public record Cerdo(String nombre, String lema, int color, int paga, int gana) {
		private static final StreamCodec<FriendlyByteBuf, Cerdo> STREAM_CODEC = StreamCodec.of((b, c) -> b.writeUtf(c.nombre).writeUtf(c.lema).writeInt(c.color).writeVarInt(c.paga).writeVarInt(c.gana), b -> new Cerdo(b.readUtf(), b.readUtf(), b.readInt(), b.readVarInt(), b.readVarInt()));
	}

	/** Quien ha apostado en la carrera que viene o en la que se está corriendo. */
	public record Alguien(UUID id, String nombre, int cerdo, int monedas) {
		private static final StreamCodec<FriendlyByteBuf, Alguien> STREAM_CODEC = StreamCodec.of((b, a) -> b.writeUUID(a.id).writeUtf(a.nombre).writeVarInt(a.cerdo).writeVarInt(a.monedas), b -> new Alguien(b.readUUID(), b.readUtf(), b.readVarInt(), b.readVarInt()));
	}

	private static final StreamCodec<FriendlyByteBuf, List<Cerdo>> CERDOS = Cerdo.STREAM_CODEC.apply(ByteBufCodecs.list());
	private static final StreamCodec<FriendlyByteBuf, List<Alguien>> TODOS = Alguien.STREAM_CODEC.apply(ByteBufCodecs.list());

	public static final Type<CarreraPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "carrera"));
	public static final StreamCodec<FriendlyByteBuf, CarreraPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		b.writeVarInt(p.que).writeVarInt(p.fase).writeVarInt(p.tics).writeVarInt(p.saldo).writeUtf(p.frase).writeUtf(p.aviso);
		CERDOS.encode(b, p.cerdos);
		for (List<Integer> l : List.of(p.va, p.orden, p.ultimos, p.pista, p.mia)) {
			NUMEROS.encode(b, l);
		}
		TODOS.encode(b, p.apuestas);
	}, b -> new CarreraPayload(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readUtf(), CERDOS.decode(b), NUMEROS.decode(b), NUMEROS.decode(b), NUMEROS.decode(b), NUMEROS.decode(b), NUMEROS.decode(b), TODOS.decode(b)));

	@Override
	public Type<CarreraPayload> type() {
		return TYPE;
	}
}
