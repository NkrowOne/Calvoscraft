package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Lo que pide el panel del mapa sobre los amigos. El servidor contesta con GentePayload.
 *
 * @param quien a quién afecta, o null
 * @param busca el nombre que se está buscando, o vacío
 */
public record PideGentePayload(Que que, UUID quien, String busca) implements CustomPacketPayload {
	public enum Que {
		/** Solo la lista. */
		VER,
		/** Enviar una solicitud de amistad, y cancelarla o quitar a quien ya es amigo. */
		ANADIR, QUITAR,
		/** Salir o no en el mapa de todos sus amigos, y en el de uno. */
		OCULTARME, ESCONDERME,
		/** Rechazar su solicitud. */
		DESCARTAR,
		/** Dar o retirar el permiso para construir. Solo si el servidor ha enviado PermisosPayload: uno anterior no lo entiende. */
		PERMITIR
	}

	public static final int LARGO = 40;
	public static final Type<PideGentePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "pide_gente"));
	public static final StreamCodec<FriendlyByteBuf, PideGentePayload> STREAM_CODEC = StreamCodec.of(PideGentePayload::escribir, PideGentePayload::leer);

	private static void escribir(FriendlyByteBuf b, PideGentePayload p) {
		b.writeEnum(p.que);
		b.writeBoolean(p.quien != null);
		if (p.quien != null) {
			b.writeUUID(p.quien);
		}
		b.writeUtf(p.busca, LARGO);
	}

	private static PideGentePayload leer(FriendlyByteBuf b) {
		return new PideGentePayload(b.readEnum(Que.class), b.readBoolean() ? b.readUUID() : null, b.readUtf(LARGO));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
