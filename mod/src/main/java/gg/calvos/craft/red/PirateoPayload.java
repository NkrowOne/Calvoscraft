package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * La prueba del aparato pirata, para quien tiene su ventana abierta (cliente/PirateoPropio.java).
 * Solo lleva lo que se puede ver en ese momento: ni la secuencia entera ni lo que vendrá después.
 *
 * @param que una de las constantes
 * @param fase lo que se ve, otra de ellas
 * @param nombre el de la prueba y, al terminar, cómo ha ido
 * @param textos en qué consiste y, al terminar, qué pasa ahora
 * @param tics los que quedan, de los que había
 * @param van lo que lleva hecho en esta ronda, de cuantos. Mientras se enseña la secuencia, por cuál va
 * @param perdona si todavía puede fallar una vez
 * @param lleva cuánto hace que corre lo que se ve, en tics: la luz o los botones. Negativo, si aún no ha empezado
 * @param paso lo que tarda la luz en cambiar de casilla, o lo que hay para cada botón, en tics
 * @param zona la casilla en la que hay que pararla, de casillas
 * @param pide lo que hay que pulsar
 * @param colores el que se enseña, los que ya ha repetido o el de cada botón; y figuras, la de cada botón
 * @param reloj el tic del servidor en el que se manda: con él, la ventana calcula por dónde va la luz aunque un aviso llegue tarde
 */
public record PirateoPayload(
	int que, int fase, String nombre, List<String> textos, int tics, int habia, int ronda, int rondas, int van, int cuantos, boolean perdona, int lleva, int paso, int zona, int casillas, String pide, List<Integer> colores, List<Integer> figuras, int reloj
) implements CustomPacketPayload {
	/** Abrir la ventana, ponerla al día, cerrarla, y cómo termina la prueba. */
	public static final int ABRE = 0, SIGUE = 1, CIERRA = 2, SUPERADA = 3, FALLADA = 4;
	public static final int LEE = 0, MIRA = 1, REPITE = 2, PULSO = 3, REFLEJOS = 4;

	private static final StreamCodec<FriendlyByteBuf, List<Integer>> NUMEROS = ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list());
	private static final StreamCodec<FriendlyByteBuf, List<String>> TEXTOS = ByteBufCodecs.STRING_UTF8.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list());

	public static final Type<PirateoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "pirateo"));
	public static final StreamCodec<FriendlyByteBuf, PirateoPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
		b.writeVarInt(p.que).writeVarInt(p.fase).writeUtf(p.nombre);
		TEXTOS.encode(b, p.textos);
		b.writeVarInt(p.tics).writeVarInt(p.habia).writeVarInt(p.ronda).writeVarInt(p.rondas).writeVarInt(p.van).writeVarInt(p.cuantos);
		b.writeBoolean(p.perdona);
		b.writeShort(p.lleva);
		b.writeVarInt(p.paso).writeVarInt(p.zona).writeVarInt(p.casillas).writeUtf(p.pide);
		NUMEROS.encode(b, p.colores);
		NUMEROS.encode(b, p.figuras);
		b.writeVarInt(p.reloj);
	}, b -> new PirateoPayload(
		b.readVarInt(), b.readVarInt(), b.readUtf(), TEXTOS.decode(b), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readShort(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), NUMEROS.decode(b), NUMEROS.decode(b), b.readVarInt()
	));

	@Override
	public Type<PirateoPayload> type() {
		return TYPE;
	}
}
