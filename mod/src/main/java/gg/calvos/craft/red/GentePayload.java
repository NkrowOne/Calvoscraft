package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * La gente del panel del mapa (cliente/MapaPropio.java): los amigos de quien lo recibe, sus solicitudes y, si ha escrito un nombre, a quién ha encontrado.
 * Dónde está cada uno no va aquí, sino en AmigosPayload.
 *
 * @param oculto si ha pedido no salir en el mapa de sus amigos
 * @param busca lo que se buscó, para no enseñar los resultados de un texto anterior
 */
public record GentePayload(boolean oculto, List<Persona> amigos, String busca, List<Persona> hallados) implements CustomPacketPayload {
	/** Lo que hay entre los dos: nada, le ha enviado una solicitud y falta su respuesta, son amigos, o es el otro quien espera la suya. */
	public enum Trato {
		NADA, ESPERA, MUTUO, TE_ANADIO
	}

	/**
	 * @param escondido si le ha pedido al mapa que no le enseñe a esta persona dónde está
	 * @param parcela la entrada de su parcela, o null si no tiene
	 */
	public record Persona(UUID id, String nombre, Trato trato, boolean enLinea, boolean bedrock, boolean escondido, BlockPos parcela) {
	}

	public static final Type<GentePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "gente"));
	public static final StreamCodec<FriendlyByteBuf, GentePayload> STREAM_CODEC = StreamCodec.of(GentePayload::escribir, GentePayload::leer);

	private static void escribir(FriendlyByteBuf b, GentePayload p) {
		b.writeBoolean(p.oculto);
		lista(b, p.amigos);
		b.writeUtf(p.busca);
		lista(b, p.hallados);
	}

	private static void lista(FriendlyByteBuf b, List<Persona> l) {
		b.writeVarInt(l.size());
		for (Persona p : l) {
			b.writeUUID(p.id);
			b.writeUtf(p.nombre);
			b.writeEnum(p.trato);
			b.writeBoolean(p.enLinea);
			b.writeBoolean(p.bedrock);
			b.writeBoolean(p.escondido);
			b.writeBoolean(p.parcela != null);
			if (p.parcela != null) {
				b.writeBlockPos(p.parcela);
			}
		}
	}

	private static List<Persona> lista(FriendlyByteBuf b) {
		List<Persona> l = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			l.add(new Persona(b.readUUID(), b.readUtf(), b.readEnum(Trato.class), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean() ? b.readBlockPos() : null));
		}
		return l;
	}

	private static GentePayload leer(FriendlyByteBuf b) {
		return new GentePayload(b.readBoolean(), lista(b), b.readUtf(), lista(b));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
