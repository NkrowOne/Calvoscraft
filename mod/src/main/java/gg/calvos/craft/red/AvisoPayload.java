package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Un aviso que solo informa y se retira solo (juego/Peticiones.avisar): una tarjeta dorada y sin teclas, del ancho de las de petición.
 *
 * @param id de qué es: «lugar:mercado». Otro con el mismo lo sustituye
 * @param figura la miniatura de textures/gui/titulo
 * @param apartado de qué va: «Lugar descubierto · 3 de 13»
 * @param premio lo que se gana, a la derecha, o vacío
 * @param detalle una frase
 * @param quedan los tics que está a la vista; con 0, se retira
 */
public record AvisoPayload(String id, String figura, String apartado, String titulo, String premio, String detalle, int quedan) implements CustomPacketPayload {
	public static final Type<AvisoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "aviso"));
	public static final StreamCodec<FriendlyByteBuf, AvisoPayload> STREAM_CODEC = StreamCodec.of(AvisoPayload::escribir, AvisoPayload::leer);

	/** Con lo que empieza el que solo dice lo que paga un logro de Minecraft; detrás va cuál. La tarjeta la pone el cliente al recibir el logro. */
	public static final String LOGRO = "logro:";

	/** Con lo que empieza el de un amigo que se ha conectado; detrás va quién, para enseñar su cara, o nada si son varios. Es una tarjeta fina, de una sola línea. */
	public static final String AMIGO = "amigo:";

	public boolean fina() {
		return this.id.startsWith(AMIGO);
	}

	private static void escribir(FriendlyByteBuf b, AvisoPayload a) {
		b.writeUtf(a.id);
		b.writeUtf(a.figura);
		b.writeUtf(a.apartado);
		b.writeUtf(a.titulo);
		b.writeUtf(a.premio);
		b.writeUtf(a.detalle);
		b.writeVarInt(a.quedan);
	}

	private static AvisoPayload leer(FriendlyByteBuf b) {
		return new AvisoPayload(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
