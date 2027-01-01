package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * La votación del próximo juego y su sorteo (juego/Votacion), que se ven en una tarjeta (cliente/TarjetaVotacion).
 *
 * @param muestra si la tarjeta sale aunque no esté: las que solo ponen los votos al día no la devuelven a quien la ha dejado pasar
 * @param otra si es para jugar otra partida al terminar una
 * @param fuera si está fuera de la ciudad: al votar, viaja
 * @param hacenFalta los votos con los que se juega
 * @param premio lo más que puede ganar, o 0 si hoy ya no gana más
 * @param quedan los tics que quedan; con 0, la tarjeta se retira
 * @param mia la opción que ha votado, o -1
 * @param papeletas durante el sorteo, la opción de cada voto
 * @param sale la papeleta elegida, o -1 si todavía se está votando
 */
public record VotacionPayload(
	boolean muestra, boolean otra, boolean fuera, int hacenFalta, int premio, int quedan, int total, int mia, List<Opcion> opciones, List<Integer> papeletas, int sale
) implements CustomPacketPayload {
	/** Lo que gira el sorteo y lo que se lee el resultado antes de dar paso a la tarjeta del juego, en tics. */
	public static final int GIRA = 84, LEE = 46;

	public record Opcion(String clave, String nombre, String breve, List<UUID> votan) {
	}

	public static final Type<VotacionPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "votacion"));
	public static final StreamCodec<FriendlyByteBuf, VotacionPayload> STREAM_CODEC = StreamCodec.of(VotacionPayload::escribir, VotacionPayload::leer);

	public static VotacionPayload retirar() {
		return new VotacionPayload(false, false, false, 0, 0, 0, 0, -1, List.of(), List.of(), -1);
	}

	/** La misma sin lo que cambia solo con el reloj, para saber si hay algo nuevo que enseñar. */
	public VotacionPayload sinReloj() {
		return new VotacionPayload(false, this.otra, this.fuera, this.hacenFalta, this.premio, 1, this.total, this.mia, this.opciones, this.papeletas, this.sale);
	}

	/** Con una sola opción en la urna no hay nada que girar. */
	public static int dura(List<Integer> papeletas) {
		return (papeletas.stream().distinct().count() > 1 ? GIRA : 0) + LEE;
	}

	private static void escribir(FriendlyByteBuf b, VotacionPayload v) {
		b.writeBoolean(v.muestra);
		b.writeBoolean(v.otra);
		b.writeBoolean(v.fuera);
		b.writeVarInt(v.hacenFalta);
		b.writeVarInt(v.premio);
		b.writeVarInt(v.quedan);
		b.writeVarInt(v.total);
		b.writeVarInt(v.mia + 1);
		b.writeVarInt(v.opciones.size());
		for (Opcion o : v.opciones) {
			b.writeUtf(o.clave);
			b.writeUtf(o.nombre);
			b.writeUtf(o.breve);
			b.writeVarInt(o.votan.size());
			o.votan.forEach(b::writeUUID);
		}
		b.writeVarInt(v.papeletas.size());
		v.papeletas.forEach(b::writeVarInt);
		b.writeVarInt(v.sale + 1);
	}

	private static VotacionPayload leer(FriendlyByteBuf b) {
		boolean muestra = b.readBoolean(), otra = b.readBoolean(), fuera = b.readBoolean();
		int hacenFalta = b.readVarInt(), premio = b.readVarInt(), quedan = b.readVarInt(), total = b.readVarInt(), mia = b.readVarInt() - 1;
		List<Opcion> opciones = new ArrayList<>();
		for (int i = b.readVarInt(); i > 0; i--) {
			String clave = b.readUtf(), nombre = b.readUtf(), breve = b.readUtf();
			List<UUID> votan = new ArrayList<>();
			for (int k = b.readVarInt(); k > 0; k--) {
				votan.add(b.readUUID());
			}
			opciones.add(new Opcion(clave, nombre, breve, votan));
		}
		List<Integer> papeletas = new ArrayList<>();
		for (int i = b.readVarInt(); i > 0; i--) {
			papeletas.add(b.readVarInt());
		}
		return new VotacionPayload(muestra, otra, fuera, hacenFalta, premio, quedan, total, mia, opciones, papeletas, b.readVarInt() - 1);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
