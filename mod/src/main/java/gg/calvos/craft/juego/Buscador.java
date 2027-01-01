package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.red.BuscarPayload;
import gg.calvos.craft.red.HalladosPayload;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/**
 * Encuentra a un jugador con unas letras de su nombre, esté en línea o no. Nunca elige por nadie: enseña los que coinciden y cada uno lleva su
 * cuenta exacta, porque «Nkrow» y «.Nkrow» pueden ser dos personas.
 *
 * {@link #buscar} da solo la lista. Para una ventana completa se crea un {@link Uso} y se abre con {@link #abrir}: con el modpack, los nombres
 * salen mientras se escribe (cliente/VentanaPropia.java); sin él y en Bedrock, al pulsar «Buscar».
 */
public final class Buscador {
	/** Cuántos nombres se enseñan a la vez. */
	static final int CABEN = 6;
	/** Las búsquedas de un jugador en {@link #TRAMO} tics: escribir deprisa no llega ni a la mitad. */
	private static final int TOPE = 24, TRAMO = 40;
	private static final Map<String, Uso> USOS = new HashMap<>();
	private static final Map<UUID, int[]> FRENO = new HashMap<>();

	private Buscador() {
	}

	/**
	 * @param unida juega con la misma partida desde Java y desde Bedrock
	 * @param amigo es amigo de quien busca
	 */
	public record Hallado(UUID id, String nombre, boolean enLinea, boolean bedrock, boolean unida, boolean amigo) {
		String cuenta() {
			return this.unida ? "Java y Bedrock" : this.bedrock ? "Bedrock" : "Java";
		}
	}

	/**
	 * Para qué se busca.
	 *
	 * @param pregunta lo que se lee encima de la casilla
	 * @param orden lo que se ejecuta al elegir, con «%s» donde va la cuenta. También recibe lo escrito a mano: se entiende con {@link #elegido}
	 * @param sugeridos a quién se ofrece antes de escribir nada, por orden
	 * @param nota lo que se explica debajo de cada nombre
	 */
	record Uso(String clave, String titulo, String pregunta, String orden, Function<ServerPlayer, Stream<UUID>> sugeridos, Function<Hallado, String> nota, String volver) {
		Uso {
			if (!orden.startsWith("/") || !orden.contains("%s")) {
				throw new IllegalArgumentException(orden);
			}
		}
	}

	static Uso uso(Uso u) {
		USOS.put(u.clave, u);
		return u;
	}

	public static void registrar() {
		PayloadTypeRegistry.serverboundPlay().register(BuscarPayload.TYPE, BuscarPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(HalladosPayload.TYPE, HalladosPayload.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(BuscarPayload.TYPE, (p, ctx) -> ctx.server().execute(() -> pedir(ctx.player(), p)));
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> s.execute(() -> FRENO.remove(h.player.getUUID()))); // Llega por el hilo de la red.
	}

	// ---- La búsqueda ----

	/**
	 * Quienes tienen esas letras en el nombre, salvo quien busca: antes el que se llama justo así, luego sus amigos, los que están en línea, los que empiezan
	 * por ellas y los que han recogido su regalo diario hace menos. Con menos de tres letras, solo el nombre exacto. Un punto delante deja solo las cuentas de Bedrock.
	 */
	public static List<Hallado> buscar(ServerPlayer j, String escrito) {
		return buscar(j.getUUID(), escrito);
	}

	/** Lo mismo para quien no está en el juego: busca desde el launcher. */
	static List<Hallado> buscar(UUID quien, String escrito) {
		UUID yo = Cuentas.titular(quien);
		String busca = escrito.strip().toLowerCase(Locale.ROOT), llano = llano(busca);
		if (busca.isEmpty()) {
			return List.of();
		}
		boolean bastan = BuscarPayload.bastan(busca), bedrock = busca.startsWith("."), sinSignos = llano.length() >= BuscarPayload.LETRAS;
		record Candidato(Hallado h, int nota, long dia) {
		}
		List<Candidato> todos = new ArrayList<>();
		Parcelas.jugadores().forEach((id, nombre) -> {
			String n = nombre.toLowerCase(Locale.ROOT), l = llano(n);
			boolean igual = n.equals(busca);
			if (!igual && (!bastan || bedrock && !n.startsWith(".") || !n.contains(busca) && !(sinSignos && l.contains(llano)))) {
				return;
			}
			UUID titular = Cuentas.titular(id);
			if (!titular.equals(yo)) {
				Hallado h = de(yo, titular);
				todos.add(new Candidato(h, igual ? 0 : (h.amigo ? 1 : 5) + (h.enLinea ? 0 : 2) + (l.startsWith(llano) ? 0 : 1), Parcelas.cuenta(titular).dia));
			}
		});
		todos.sort(Comparator.comparingInt(Candidato::nota).thenComparing(Candidato::dia, Comparator.reverseOrder()).thenComparing(c -> llano(c.h.nombre.toLowerCase(Locale.ROOT))).thenComparing(c -> c.h.bedrock));
		Map<UUID, Hallado> l = new LinkedHashMap<>(); // Las dos cuentas de quien las ha unido son la misma persona.
		todos.forEach(c -> l.putIfAbsent(c.h.id, c.h));
		return List.copyOf(l.values());
	}

	/** Sin tildes ni signos, para que «juan p» encuentre a «Juan_P». */
	private static String llano(String t) {
		return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("[^\\p{L}\\p{N}]", "");
	}

	/** Un administrador oculto consta como desconectado para los demás. */
	private static Hallado de(UUID yo, UUID id) {
		return new Hallado(id, Parcelas.nombre(id), Amistades.enLinea(yo, id), id.getMostSignificantBits() == 0, Cuentas.unida(id), Amistades.son(yo, id));
	}

	/** La cuenta que se ha elegido en la lista, por su identificador, o la que se llama exactamente así. Null si no hay ninguna. */
	static UUID elegido(String escrito) {
		String t = escrito.strip();
		if (t.length() == 36) {
			try {
				UUID id = UUID.fromString(t);
				return Parcelas.jugadores().containsKey(id) ? id : null;
			} catch (IllegalArgumentException e) {
				return null;
			}
		}
		return t.isEmpty() ? null : Parcelas.buscar(t);
	}

	// ---- La ventana ----

	/** @param escrito lo que ya se ha escrito, o vacío; @param error por qué no sirve lo que se ha elegido, o null */
	static void abrir(ServerPlayer j, Uso uso, String escrito, String error) {
		boolean viva = !Formularios.usa(j) && ServerPlayNetworking.canSend(j, HalladosPayload.TYPE);
		String t = escrito.strip();
		List<Hallado> todos = t.isEmpty() ? List.of() : buscar(j, t);
		// Con la búsqueda viva, los que coinciden llegan aparte: aquí van los de antes de escribir.
		List<Hallado> salen = viva || todos.isEmpty() ? sugeridos(j, uso) : todos.stream().limit(CABEN).toList();
		List<ActionButton> botones = new ArrayList<>();
		if (!viva) {
			botones.add(Ventanas.principal(Ventanas.boton("spyglass", "Buscar", "&7Con tres letras del nombre", 220, Ventanas.plantilla(uso.orden.substring(1).formatted("$(nombre)")))));
		}
		for (Hallado h : salen) {
			ActionButton b = Ventanas.deJugador(h.nombre, "&f" + h.nombre, "&7" + uso.nota.apply(h), 220, Ventanas.orden(orden(uso, h)));
			botones.add(h.enLinea ? Ventanas.con(b, "linea") : b);
		}
		DialogBody dice = Ventanas.texto(error != null ? "&c" + error : viva || t.isEmpty() ? "&f" + uso.pregunta : resultado(t, todos.size()));
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&l" + uso.titulo), "v=1" + (viva ? ";busca=" + uso.clave : "")), true, DialogAction.CLOSE, List.of(dice),
			List.of(Ventanas.campo("nombre", "Nombre del jugador", BuscarPayload.LARGO, t.length() <= BuscarPayload.LARGO ? t : "")), botones,
			uso.volver == null ? Ventanas.boton("Cerrar", null, 100, null) : Ventanas.boton("Volver", null, 100, Ventanas.orden(uso.volver)), viva ? 2 : 1
		);
	}

	private static String resultado(String escrito, int cuantos) {
		String t = Escritura.limpio(escrito);
		if (cuantos == 0) {
			return "&c" + (BuscarPayload.bastan(escrito) ? "Ningún jugador coincide con &e" + t + "&c. Revisa cómo se escribe." : "Escribe al menos tres letras del nombre.");
		}
		return "&f" + (cuantos == 1 ? "Un jugador coincide" : cuantos + " jugadores coinciden") + " con &e" + t + "&f."
			+ (cuantos > CABEN ? "\n&7Se muestran los " + CABEN + " primeros. Escribe más letras para ver menos nombres." : "");
	}

	private static List<Hallado> sugeridos(ServerPlayer j, Uso uso) {
		return uso.sugeridos.apply(j).map(Cuentas::titular).distinct().filter(id -> !id.equals(j.getUUID())).limit(CABEN).map(id -> de(j.getUUID(), id)).toList();
	}

	private static String orden(Uso uso, Hallado h) {
		return uso.orden.formatted(h.id);
	}

	/** Lo que va escribiendo quien tiene la ventana abierta con el modpack. */
	private static void pedir(ServerPlayer j, BuscarPayload p) {
		Uso uso = USOS.get(p.uso());
		if (uso == null || !Sesion.iniciada(j) || !BuscarPayload.bastan(p.escrito()) || frenado(j)) {
			return;
		}
		List<Hallado> l = buscar(j, p.escrito());
		ServerPlayNetworking.send(j, new HalladosPayload(
			p.escrito(), Math.max(0, l.size() - CABEN), l.stream().limit(CABEN).map(h -> new HalladosPayload.Fila(h.nombre, uso.nota.apply(h), h.enLinea, orden(uso, h))).toList()
		));
	}

	private static boolean frenado(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount();
		int[] f = FRENO.computeIfAbsent(j.getUUID(), id -> new int[] {ahora, 0});
		if (ahora - f[0] >= TRAMO) {
			f[0] = ahora;
			f[1] = 0;
		}
		return ++f[1] > TOPE;
	}
}
