package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Quién construye con quién. El permiso lo da el dueño y vale en todas sus parcelas y en todas sus bases. No tiene que ver con ser amigos (ver {@link Amistades}):
 * se le puede dar a cualquiera, y un amigo no lo tiene hasta que se le da. Al elegir a quién, los amigos salen los primeros.
 */
final class Permisos {
	static final String TITULO = "Permisos para construir", BUSCAR = "Dar permiso";
	static final String ABRIR = "/parcela permisos";
	/** Desde dónde se ha pulsado, para volver ahí: esta ventana, la ficha de un jugador o, con su número, la de una parcela. */
	static final String AQUI = "lista", FICHA = "ficha";
	private static final int POR_PAGINA = 10, OFRECIDOS = 6;
	/** Dar, retirar y volver a dar un permiso no repite el aviso hasta pasado este tiempo, en tics. */
	private static final int REPETIR = 10 * 60 * 20;
	private static final Map<String, Integer> AVISADOS = new HashMap<>();

	private static final Buscador.Uso A_QUIEN = Buscador.uso(new Buscador.Uso(
		"permisos", BUSCAR, "¿Quién podrá construir y abrir cofres contigo?", ABRIR + " dar %s " + AQUI, j -> posibles(j).stream(),
		h -> (h.amigo() ? "Amigo · " : "") + h.cuenta() + (h.enLinea() ? " · En línea" : ""), ABRIR
	));

	private Permisos() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> ordenes(String nombre) {
		return literal(nombre)
			.executes(c -> Comandos.con(c, (j, x) -> abrir(j, 1, null)))
			.then(literal("pagina").then(argument("pagina", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> abrir(j, numero(x, "pagina"), null)))))
			.then(literal("dar").executes(c -> Comandos.con(c, (j, x) -> Buscador.abrir(j, A_QUIEN, "", null))).then(jugador((j, x) -> dar(j, x))))
			.then(literal("retirar").then(jugador((j, x) -> preguntar(j, x))
				.then(argument("ventana", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> preguntar(j, x)))
					.then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> retirar(j, x)))))));
	}

	private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> jugador(Comandos.Accion que) {
		return argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES).executes(c -> Comandos.con(c, que))
			.then(argument("ventana", StringArgumentType.word()).executes(c -> Comandos.con(c, que)));
	}

	private static int numero(CommandContext<CommandSourceStack> c, String cual) {
		String n = StringArgumentType.getString(c, cual);
		return n.matches("\\d{1,4}") ? Integer.parseInt(n) : 1;
	}

	// ---- Dar y retirar ----

	/** Si tiene dónde construir con alguien. */
	static boolean conSitio(UUID id) {
		return !Parcelas.de(id).isEmpty() || Bases.tiene(id);
	}

	/** @return lo que se le dice a quien lo da */
	static String dar(ServerPlayer j, UUID quien) {
		UUID id = Cuentas.titular(quien);
		String nombre = Parcelas.nombre(id);
		if (id.equals(j.getUUID())) {
			return "Tú ya puedes construir en tus parcelas y en tus bases.";
		}
		if (Parcelas.permite(j.getUUID(), id)) {
			return nombre + " ya tiene permiso para construir contigo.";
		}
		Parcelas.permitir(j.getUUID(), id);
		boolean sitio = conSitio(j.getUUID());
		if (avisable(j.getUUID() + " " + id) && !Nombres.ignora(id, j)) {
			avisar(j, id, sitio ? "Puedes construir en sus parcelas y en sus bases" : "Podrás construir en su parcela cuando la tenga");
		}
		return sitio ? nombre + " ya puede construir y abrir cofres en tus parcelas y en tus bases." : nombre + " podrá construir contigo cuando tengas una parcela o una base.";
	}

	static String retirar(ServerPlayer j, UUID quien) {
		// Si se dio antes de que esa persona uniera sus cuentas, lo tiene la otra.
		boolean tenia = Parcelas.retirar(j.getUUID(), quien) | Parcelas.retirar(j.getUUID(), Cuentas.titular(quien));
		return tenia ? Parcelas.nombre(quien) + " ya no puede construir contigo." : Parcelas.nombre(quien) + " no tiene permiso para construir contigo.";
	}

	private static boolean avisable(String cual) {
		int t = CalvosCraft.servidor().getTickCount();
		AVISADOS.values().removeIf(hasta -> hasta <= t);
		return AVISADOS.putIfAbsent(cual, t + REPETIR) == null;
	}

	private static void avisar(ServerPlayer j, UUID id, String que) {
		String yo = j.getGameProfile().name();
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (otro == null) {
			Buzon.dejar(id, "parcela", yo + " te ha dado permiso", que, Parcelas.de(j.getUUID()).isEmpty() ? "/perfil amigos" : "/parcela visitar " + yo);
		} else {
			Notificaciones.decir(otro, Notificaciones.Tipo.AMIGOS, Texto.aviso("&a" + yo + " te ha dado permiso para construir. &f" + que + "."));
		}
	}

	// ---- La ventana ----

	/** A quién se ofrece: primero sus amigos, los que están en línea antes, y después los demás jugadores en línea, los más cercanos antes. */
	private static List<UUID> posibles(ServerPlayer j) {
		Set<UUID> tienen = Parcelas.permitidos(j.getUUID());
		return Stream.concat(Amistades.ordenados(j.getUUID()).stream(), Ventanas.conectados(j).stream().map(Parcelas::buscar).filter(Objects::nonNull)).distinct().filter(id -> !tienen.contains(id)).toList();
	}

	/** Quiénes lo tienen: primero sus amigos y, dentro de cada grupo, por nombre. */
	private static List<UUID> tienen(ServerPlayer j) {
		Set<UUID> amigos = Amistades.amigos(j.getUUID());
		return Parcelas.permitidos(j.getUUID()).stream().sorted(Comparator.comparing((UUID id) -> !amigos.contains(id)).thenComparing(Parcelas::nombre, String.CASE_INSENSITIVE_ORDER)).toList();
	}

	static void abrir(ServerPlayer j, int pagina, String aviso) {
		List<UUID> todos = tienen(j);
		int paginas = Math.max(1, Math.ceilDiv(todos.size(), POR_PAGINA)), esta = Math.clamp(pagina, 1, paginas);
		List<ActionButton> suyos = new ArrayList<>(todos.stream().skip((esta - 1L) * POR_PAGINA).limit(POR_PAGINA).map(id -> conPermiso(j, id, AQUI)).toList());
		if (paginas > 1) {
			suyos.add(boton("spectral_arrow", esta < paginas ? "&fVer más" : "&fVolver al principio", null, Ventanas.CORTO, orden(ABRIR + " pagina " + (esta < paginas ? esta + 1 : 1))));
		}
		List<ActionButton> otros = new ArrayList<>(posibles(j).stream().limit(OFRECIDOS).map(id -> sinPermiso(j, id, AQUI)).toList()), botones = new ArrayList<>();
		ActionButton buscar = boton("spyglass", "&aBuscar a un jugador", "&7Aunque no esté en línea ni sea tu amigo", 220, orden(ABRIR + " dar"));
		if (suyos.isEmpty() && otros.isEmpty()) {
			botones.add(principal(buscar));
		} else {
			otros.add(buscar);
			if (!suyos.isEmpty()) {
				botones.addAll(Ventanas.grupo("Construyen contigo", suyos));
			}
			botones.addAll(Ventanas.grupo(BUSCAR, otros));
		}
		String explica = conSitio(j.getUUID()) ? "&fPueden construir y abrir cofres en todas tus parcelas y en todas tus bases, aunque no estés en línea."
			: "&fPodrán construir contigo cuando tengas una parcela o una base. La primera parcela es &agratuita&f: escribe &e/parcela&f.";
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&l" + TITULO), paginas > 1 ? "v=1;pagina=" + esta + "/" + paginas + ";cuantos=" + todos.size() + " jugadores" : "v=1"), true, DialogAction.CLOSE,
			List.of(texto(Administracion.con(aviso == null ? null : "&e" + aviso, explica + "\n&7Tus amigos no pueden construir hasta que les das permiso."))), List.of(), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	private static ActionButton conPermiso(ServerPlayer j, UUID id, String ventana) {
		String n = Parcelas.nombre(id);
		return Ventanas.deJugador(n, "&f" + n + "  &c✕", "&7" + (Amistades.son(j.getUUID(), id) ? "Amigo. " : "") + "Haz clic para retirarle el permiso", Ventanas.CORTO, orden(ABRIR + " retirar " + id + " " + ventana));
	}

	private static ActionButton sinPermiso(ServerPlayer j, UUID id, String ventana) {
		String n = Parcelas.nombre(id);
		return Ventanas.deJugador(n, "&aPermitir a &f" + n, "&7" + (Amistades.son(j.getUUID(), id) ? "Amigo. " : "Está en línea. ") + "Podrá construir y abrir cofres contigo", Ventanas.CORTO, orden(ABRIR + " dar " + id + " " + ventana));
	}

	/** Para la ventana de una parcela suya: quién construye con él, y dar o retirar el permiso sin salir de ella. */
	static List<ActionButton> enParcela(ServerPlayer j, int parcela) {
		int caben = 3;
		List<UUID> todos = tienen(j);
		int salen = todos.size() > caben ? caben - 1 : caben;
		List<ActionButton> l = new ArrayList<>(todos.stream().limit(salen).map(id -> conPermiso(j, id, String.valueOf(parcela))).toList());
		if (todos.size() > salen) {
			l.add(boton("player_head", "&fVer los " + todos.size(), "&7Todos los que construyen contigo", Ventanas.CORTO, orden(ABRIR)));
		}
		posibles(j).stream().limit(Math.min(2, caben - l.size())).forEach(id -> l.add(sinPermiso(j, id, String.valueOf(parcela))));
		l.add(boton("writable_book", "&aDar permiso a alguien", "&7Aunque no esté en línea ni sea tu amigo", Ventanas.CORTO, orden(ABRIR + " dar")));
		return l;
	}

	// ---- Los comandos ----

	private static String ventana(CommandContext<CommandSourceStack> c) {
		return c.getNodes().stream().anyMatch(n -> n.getNode().getName().equals("ventana")) ? StringArgumentType.getString(c, "ventana") : null;
	}

	private static void dar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		String escrito = StringArgumentType.getString(c, "jugador");
		UUID id = Buscador.elegido(escrito);
		if (id == null) {
			Buscador.abrir(j, A_QUIEN, escrito, null);
		} else {
			volver(j, ventana(c), id, dar(j, id));
		}
	}

	/** Un clic sin querer o un nombre mal escrito no le quitan el permiso a nadie. */
	private static void preguntar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID id = Comandos.pedido(j, c);
		if (id == null) {
			return;
		}
		String n = Parcelas.nombre(id), ventana = Objects.requireNonNullElse(ventana(c), AQUI);
		if (!Parcelas.permite(j.getUUID(), id)) {
			volver(j, ventana(c), id, n + " no tiene permiso para construir contigo.");
			return;
		}
		Administracion.confirmar(
			j, "¿Seguro que quieres retirar el permiso a " + n + "?", "&fNo podrá construir ni abrir cofres en tus parcelas y en tus bases." + (Amistades.son(j.getUUID(), id) ? " Seguiréis siendo amigos." : ""),
			"No, mantener el permiso", "&cSí, retirarlo", ABRIR + " retirar " + id + " " + ventana + " confirmar",
			ventana.equals(FICHA) ? "/amigos ficha " + id : ventana.matches("\\d+") ? "/parcela opciones " + ventana : ABRIR
		);
	}

	private static void retirar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID id = Comandos.pedido(j, c);
		if (id != null) {
			volver(j, ventana(c), id, retirar(j, id));
		}
	}

	/** Donde estaba, con la lista al día. Desde el chat, se le contesta en el chat. */
	private static void volver(ServerPlayer j, String ventana, UUID de, String aviso) {
		if (AQUI.equals(ventana)) {
			abrir(j, 1, aviso);
		} else if (FICHA.equals(ventana)) {
			MenuAmigos.ficha(j, de, aviso);
		} else {
			j.sendSystemMessage(Texto.aviso("&f" + aviso));
			Parcelas.de(j.getUUID()).stream().filter(p -> String.valueOf(p.id()).equals(ventana)).findFirst().ifPresent(p -> Ventanas.parcela(j, p));
		}
	}
}
