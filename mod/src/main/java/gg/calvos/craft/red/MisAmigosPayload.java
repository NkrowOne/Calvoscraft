package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.GentePayload.Trato;
import gg.calvos.craft.red.ListaPayload.Lugar;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Los amigos de quien lo recibe, con lo que enseña su ventana (cliente/AmigosPropio.java). Van todos a la vez: pasar de uno a otro no espera al servidor.
 *
 * @param ventana el número con el que se abre, que va en todo lo que se pide desde ella (juego/Camino.java), o 0 si solo se pone al día la que ya está abierta
 * @param vuelve si se ha llegado desde otra ventana: entonces su botón de salir es «Volver»
 * @param elige de quién se enseña la ficha, o null para dejar la que está
 * @param aviso lo que se contesta a lo último que ha hecho, o vacío
 * @param oculto si ha pedido no salir en el mapa de sus amigos
 */
public record MisAmigosPayload(int ventana, boolean vuelve, UUID elige, String aviso, boolean oculto, List<Ficha> fichas) implements CustomPacketPayload {
	/**
	 * @param lugar en qué clase de sitio está, o NINGUNO si no se puede saber
	 * @param visto hace cuánto salió del servidor, o vacío
	 * @param titulo el que lleva en el chat, o vacío
	 * @param rango el suyo como vecino, o vacío
	 * @param construye si puede construir con quien recibe esto
	 * @param deja si quien recibe esto puede construir con él
	 * @param parcelas cuántas tiene
	 * @param escondido si quien recibe esto ha pedido que no vea dónde está
	 * @param voz si ahora se le puede llamar
	 * @param pega por qué no se le pueden enviar monedas, o vacío
	 * @param piel el nombre de su skin en el servidor de Minecraft, o vacío
	 * @param fina si esa skin es la de brazos estrechos
	 */
	public record Ficha(
		UUID id, String nombre, Trato trato, boolean enLinea, Lugar lugar, String visto, String titulo, int color, String rango, boolean construye, boolean deja, int parcelas, boolean escondido, boolean voz, String pega, boolean bedrock,
		String piel, boolean fina
	) {
	}

	private static final int EN_LINEA = 1, CONSTRUYE = 2, DEJA = 4, ESCONDIDO = 8, VOZ = 16, BEDROCK = 32, FINA = 64;
	public static final Type<MisAmigosPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "mis_amigos"));
	public static final StreamCodec<FriendlyByteBuf, MisAmigosPayload> STREAM_CODEC = StreamCodec.of(MisAmigosPayload::escribir, MisAmigosPayload::leer);

	private static void escribir(FriendlyByteBuf b, MisAmigosPayload p) {
		b.writeVarInt(p.ventana);
		b.writeBoolean(p.vuelve);
		b.writeBoolean(p.elige != null);
		if (p.elige != null) {
			b.writeUUID(p.elige);
		}
		b.writeUtf(p.aviso);
		b.writeBoolean(p.oculto);
		b.writeVarInt(p.fichas.size());
		for (Ficha f : p.fichas) {
			b.writeUUID(f.id);
			b.writeUtf(f.nombre);
			b.writeEnum(f.trato);
			b.writeVarInt((f.enLinea ? EN_LINEA : 0) | (f.construye ? CONSTRUYE : 0) | (f.deja ? DEJA : 0) | (f.escondido ? ESCONDIDO : 0) | (f.voz ? VOZ : 0) | (f.bedrock ? BEDROCK : 0) | (f.fina ? FINA : 0));
			b.writeEnum(f.lugar);
			b.writeUtf(f.visto);
			b.writeUtf(f.titulo);
			b.writeInt(f.color);
			b.writeUtf(f.rango);
			b.writeVarInt(f.parcelas);
			b.writeUtf(f.pega);
			b.writeUtf(f.piel);
		}
	}

	private static MisAmigosPayload leer(FriendlyByteBuf b) {
		int ventana = b.readVarInt();
		boolean vuelve = b.readBoolean();
		UUID elige = b.readBoolean() ? b.readUUID() : null;
		String aviso = b.readUtf();
		boolean oculto = b.readBoolean();
		List<Ficha> l = new ArrayList<>();
		for (int n = b.readVarInt(); n > 0; n--) {
			UUID id = b.readUUID();
			String nombre = b.readUtf();
			Trato trato = b.readEnum(Trato.class);
			int si = b.readVarInt();
			l.add(new Ficha(
				id, nombre, trato, (si & EN_LINEA) != 0, b.readEnum(Lugar.class), b.readUtf(), b.readUtf(), b.readInt(), b.readUtf(), (si & CONSTRUYE) != 0, (si & DEJA) != 0, b.readVarInt(), (si & ESCONDIDO) != 0,
				(si & VOZ) != 0, b.readUtf(), (si & BEDROCK) != 0, b.readUtf(), (si & FINA) != 0
			));
		}
		return new MisAmigosPayload(ventana, vuelve, elige, aviso, oculto, l);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
