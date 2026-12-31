package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Una tarjeta que se acepta o se rechaza con una tecla (juego/Peticiones).
 *
 * @param figura la miniatura de textures/gui/titulo, o vacío si lleva la cara de alguien
 * @param cara el jugador que pide, o null
 * @param apartado de qué va, en la cabecera
 * @param quedan los tics que quedan; con 0, la tarjeta se retira
 */
public record PeticionPayload(
	String id, String figura, UUID cara, String apartado, String titulo, String detalle, String aceptar, String rechazar, int quedan, int total
) implements CustomPacketPayload {
	public static final Type<PeticionPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "peticion"));
	public static final StreamCodec<FriendlyByteBuf, PeticionPayload> STREAM_CODEC = StreamCodec.of(PeticionPayload::escribir, PeticionPayload::leer);

	public static PeticionPayload retirar(String id) {
		return new PeticionPayload(id, "", null, "", "", "", "", "", 0, 0);
	}

	public PeticionPayload con(int quedan) {
		return new PeticionPayload(this.id, this.figura, this.cara, this.apartado, this.titulo, this.detalle, this.aceptar, this.rechazar, quedan, this.total);
	}

	public PeticionPayload titulada(String apartado) {
		return new PeticionPayload(this.id, this.figura, this.cara, apartado, this.titulo, this.detalle, this.aceptar, this.rechazar, this.quedan, this.total);
	}

	public PeticionPayload con(String detalle, String aceptar, int quedan) {
		return new PeticionPayload(this.id, this.figura, this.cara, this.apartado, this.titulo, detalle, aceptar, this.rechazar, quedan, this.total);
	}

	private static void escribir(FriendlyByteBuf b, PeticionPayload p) {
		b.writeUtf(p.id);
		b.writeUtf(p.figura);
		b.writeBoolean(p.cara != null);
		if (p.cara != null) {
			b.writeUUID(p.cara);
		}
		b.writeUtf(p.apartado);
		b.writeUtf(p.titulo);
		b.writeUtf(p.detalle);
		b.writeUtf(p.aceptar);
		b.writeUtf(p.rechazar);
		b.writeVarInt(p.quedan);
		b.writeVarInt(p.total);
	}

	private static PeticionPayload leer(FriendlyByteBuf b) {
		return new PeticionPayload(
			b.readUtf(), b.readUtf(), b.readBoolean() ? b.readUUID() : null, b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt()
		);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
