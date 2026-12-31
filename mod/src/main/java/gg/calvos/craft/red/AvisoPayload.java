package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Un aviso que solo informa y se retira solo (juego/Peticiones.avisar): una placa dorada, más pequeña que una tarjeta de petición.
 *
 * @param id «aviso:» y de qué es; los que comparten el principio, hasta los últimos dos puntos, son de la misma serie
 * @param figura la miniatura de textures/gui/titulo
 * @param apartado de qué va, en letra pequeña: «Lugar descubierto · 3 de 13»
 * @param premio lo que se gana, a la derecha del título, o vacío
 * @param detalle una frase, en dos líneas como mucho
 * @param accion lo que hace su tecla, o vacío si no hay nada que hacer
 * @param quedan los tics que está a la vista; con 0, se retira
 */
public record AvisoPayload(String id, String figura, String apartado, String titulo, String premio, String detalle, String accion, int quedan) implements CustomPacketPayload {
	public static final Type<AvisoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "aviso"));
	public static final StreamCodec<FriendlyByteBuf, AvisoPayload> STREAM_CODEC = StreamCodec.of(AvisoPayload::escribir, AvisoPayload::leer);
	/** Con lo que empieza el identificador de todos: así se distinguen de las peticiones al contestar. */
	public static final String ANTES = "aviso:";

	/** Su serie: de varios seguidos de la misma, solo el último conserva la tecla. */
	public String serie() {
		return this.id.substring(0, this.id.lastIndexOf(':') + 1);
	}

	private static void escribir(FriendlyByteBuf b, AvisoPayload a) {
		b.writeUtf(a.id);
		b.writeUtf(a.figura);
		b.writeUtf(a.apartado);
		b.writeUtf(a.titulo);
		b.writeUtf(a.premio);
		b.writeUtf(a.detalle);
		b.writeUtf(a.accion);
		b.writeVarInt(a.quedan);
	}

	private static AvisoPayload leer(FriendlyByteBuf b) {
		return new AvisoPayload(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
