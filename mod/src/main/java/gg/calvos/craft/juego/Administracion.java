package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.abrir;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.campo;
import static gg.calvos.craft.juego.Ventanas.texto;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.Level;

/**
 * El menú de administración (/admin) y las órdenes de monedas y parcelas que necesita.
 * Cada botón ejecuta una orden con los permisos de quien lo pulsa: el menú no da a nadie nada que no pudiera escribir.
 */
final class Administracion {
	static final Identifier BOTON = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "admin");
	private static final Pattern CASILLA = Pattern.compile("\\$\\((\\w+)\\)");
	private static final int TOPE = 1_000_000;
	private static final int POR_PAGINA = 12;
	private static final int ANCHO = 150;

	/** Los apartados de la guía: título y texto. */
	private static final List<String[]> GUIA = List.of(
		new String[] {"Monedas", """
			&fAbre &eJugadores&f, elige uno y pulsa &eMonedas&f. Escribe la cantidad y elige qué hacer con ella.
			&aDar &fla suma a su saldo, &6Quitar &fla resta sin bajar de cero y &bFijar &fdeja el saldo en esa cantidad.

			&7También puedes escribir:
			&e/monedas ver Nick
			&e/monedas dar Nick 500
			&e/monedas quitar Nick 200
			&e/monedas fijar Nick 1000
			&e/monedas semana &fmuestra cuántas se han creado y gastado"""},
		new String[] {"Parcelas", """
			&fEn &eParcelas &fves cuántas quedan libres y de quién es cada una.
			&aAsignar &fentrega una parcela libre sin cobrarla, aunque el jugador no esté conectado. Cada jugador puede tener una de cada tamaño.
			&cLiberar &felimina todo lo construido. No se puede deshacer y pide confirmación.

			&7También puedes escribir:
			&e/parcela admin info 12
			&e/parcela admin asignar 12 Nick
			&e/parcela admin liberar 12"""},
		new String[] {"Jugadores y sanciones", """
			&fEn la ficha de un jugador puedes ir a donde está, traerlo, ver su inventario y curarlo.
			&eExpulsar &flo desconecta, pero puede volver a entrar.
			&eSilenciar &fle impide escribir durante 30 minutos.
			&cBloquear &fle impide entrar, un día o hasta que retires el bloqueo.

			&7También puedes escribir:
			&e/kick Nick Motivo
			&e/mute Nick 30m
			&e/tempban Nick 1d Motivo
			&e/unban Nick"""},
		new String[] {"Deshacer destrozos", """
			&f1. Ve al lugar del destrozo y abre &eDestrozos&f.
			&f2. Pulsa &eInspeccionar bloques &fy haz clic en uno: verás quién lo cambió.
			&f3. Escribe el nombre del jugador y pulsa &eVista previa&f. Solo tú ves el resultado.
			&f4. Si es correcto, pulsa &aAplicar&f. Si no, &cDescartar&f.

			&7Actúa a 20 bloques a tu alrededor. El historial guarda 60 días."""},
		new String[] {"Construir en la zona protegida", """
			&fLa ciudad y los 64 bloques que la rodean están protegidos: nadie construye ni rompe en ellos, salvo en su parcela.
			&e/construir &fte da permiso en cualquier lugar, también en las parcelas de otros. Escríbelo de nuevo para retirarlo.
			&fMientras está activo, un texto en la parte superior te lo recuerda. Se desactiva al salir del servidor y al entrar en el modo creativo de una parcela.

			&7Con un hacha se tala el árbol entero: agáchate para quitar un solo tronco."""},
		new String[] {"Servidor", """
			&eAnunciar &fmuestra un mensaje a todos los jugadores.
			&eGuardar el mundo &fescribe en el disco lo que haya pendiente. No es una copia de seguridad: las copias se hacen desde el volumen &b/data &fdel alojamiento.
			&eInvisible &fte oculta de los demás jugadores. &eEspectador &fte permite volar y atravesar paredes.
			&eModo creativo &fvale en todo el servidor y se mantiene hasta que lo cambies. Al volver a supervivencia conservas lo que lleves encima, también lo creado.

			&7Para nombrar a otro administrador, escribe &e/op Nick&7. Para retirarle el permiso, &e/deop Nick&7."""}
	);

	private Administracion() {
	}

	static boolean puede(ServerPlayer j) {
		return j.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	private static CompoundTag datos(String orden) {
		CompoundTag t = new CompoundTag();
		t.putString("orden", orden);
		return t;
	}

	/** Un botón que ejecuta una orden de administrador. Si la mandara el propio Minecraft, pediría confirmación en cada clic. */
	static Action orden(String orden) {
		return new CustomAll(BOTON, Optional.of(datos(orden)));
	}

	private static MutableComponent enChat(String texto, String orden, String ayuda) {
		return Texto.de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.Custom(BOTON, Optional.of(datos(orden)))).withHoverEvent(new HoverEvent.ShowText(Texto.de(ayuda))));
	}

	/** La orden viene del cliente, así que se trata como si la hubiera escrito el jugador: con sus permisos y solo si es administrador. */
	static void pulsar(ServerPlayer j, CompoundTag t) {
		if (puede(j)) {
			ejecutar(j, CASILLA.matcher(t.getStringOr("orden", "")).replaceAll(m -> Matcher.quoteReplacement(t.getStringOr(m.group(1), ""))));
		}
	}

	private static ServerPlayer conectado(UUID id) {
		return CalvosCraft.servidor().getPlayerList().getPlayer(id);
	}

	// ---- Órdenes de monedas ----

	private static LiteralArgumentBuilder<CommandSourceStack> soloAdmin(String nombre) {
		return literal(nombre).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
	}

	static LiteralArgumentBuilder<CommandSourceStack> saldo(String nombre) {
		return soloAdmin(nombre).then(argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES).executes(c -> {
			UUID id = buscar(c.getSource(), StringArgumentType.getString(c, "jugador"));
			if (id == null) {
				return 0;
			}
			c.getSource().sendSuccess(() -> Texto.aviso("&f" + Parcelas.nombre(id) + " tiene &e" + Parcelas.cuenta(id).monedas + " monedas"), false);
			return 1;
		}));
	}

	static LiteralArgumentBuilder<CommandSourceStack> ajuste(String nombre) {
		return soloAdmin(nombre).then(
			argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES)
				.then(argument("cuantas", IntegerArgumentType.integer(nombre.equals("fijar") ? 0 : 1, TOPE)).executes(c -> {
					UUID id = buscar(c.getSource(), StringArgumentType.getString(c, "jugador"));
					if (id == null) {
						return 0;
					}
					String hecho = ajustar(id, nombre, IntegerArgumentType.getInteger(c, "cuantas"));
					c.getSource().sendSuccess(() -> Texto.aviso(hecho), true);
					return 1;
				}))
		);
	}

	private static UUID buscar(CommandSourceStack fuente, String nombre) {
		UUID id = Parcelas.buscar(nombre);
		if (id == null) {
			fuente.sendFailure(Texto.de("&cNo se encuentra a " + nombre + ". Debe haber entrado al menos una vez."));
		}
		return id;
	}

	/** @return qué ha cambiado, para quien lo ha pedido */
	private static String ajustar(UUID id, String que, int cuantas) {
		String nombre = Parcelas.nombre(id);
		int antes = Parcelas.cuenta(id).monedas;
		if (que.equals("dar")) {
			Parcelas.anotar("Entregadas por administradores", cuantas);
			Comandos.ingresar(id, cuantas, "El servidor");
			asentar(id);
			return "&fEl saldo de " + nombre + " pasa de &e" + antes + " &fa &e" + (antes + cuantas) + " monedas&f.";
		}
		int queda = que.equals("fijar") ? cuantas : Math.max(0, antes - cuantas);
		Parcelas.anotar("Ajustadas por administradores", queda - antes);
		Parcelas.cambiar(id, c -> c.monedas = queda);
		asentar(id);
		ServerPlayer otro = conectado(id);
		if (otro != null && queda != antes) {
			otro.sendSystemMessage(Texto.aviso("&fUn administrador ha ajustado tu saldo. Ahora tienes &e" + queda + " monedas"));
		}
		return "&fEl saldo de " + nombre + " pasa de &e" + antes + " &fa &e" + queda + " monedas&f.";
	}

	/** El saldo se guarda en el acto; el inventario tiene que ir a la par (ver Mercado). */
	private static void asentar(UUID id) {
		ServerPlayer j = conectado(id);
		if (j != null) {
			Mercado.asentar(j);
		}
	}

	// ---- Órdenes de parcelas ----

	private static String describir(Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		String que = "&fParcela &e" + p.id() + "&f, " + p.tamano().nombre + " de " + p.lado() + "×" + p.lado() + ": ";
		if (t == null) {
			return que + (Parcelas.libre(p) ? "&alibre&f." : "&etodavía no está disponible&f.");
		}
		String amigos = t.amigos.isEmpty() ? "ninguno" : t.amigos.stream().map(Parcelas::nombre).sorted().collect(Collectors.joining(", "));
		return que + "de &6" + Parcelas.nombre(t.dueno) + "&f. Amigos: &7" + amigos + "&f.";
	}

	static int consultar(CommandSourceStack fuente, Plano.Parcela p) {
		fuente.sendSuccess(() -> Texto.aviso(describir(p)), false);
		return 1;
	}

	/** Por qué no se le puede dar esta parcela, o null si se puede. No cuentan ni el precio ni el orden de tamaños. */
	private static String pega(UUID id, Plano.Parcela p) {
		if (!Parcelas.libre(p)) {
			return "La parcela " + p.id() + " no está disponible.";
		}
		return Parcelas.de(id).stream().anyMatch(q -> q.tamano() == p.tamano()) ? Parcelas.nombre(id) + " ya tiene una parcela " + p.tamano().nombre + "." : null;
	}

	static int asignar(CommandSourceStack fuente, Plano.Parcela p, String jugador) {
		UUID id = buscar(fuente, jugador);
		if (id == null) {
			return 0;
		}
		String pega = pega(id, p);
		if (pega != null) {
			fuente.sendFailure(Texto.de("&c" + pega));
			return 0;
		}
		String nombre = Parcelas.nombre(id);
		Parcelas.asignar(p, id);
		Entradas.escribir(Comandos.ciudad(), p, nombre);
		ServerPlayer otro = conectado(id);
		if (otro != null) {
			otro.sendSystemMessage(Texto.aviso("&aHas recibido la parcela " + p.id() + ", " + p.tamano().nombre + ". &fVe a ella con &e/parcela"));
		}
		fuente.sendSuccess(() -> Texto.aviso("&aLa parcela " + p.id() + " es ahora de " + nombre + "."), true);
		return 1;
	}

	static int pedirLiberar(CommandSourceStack fuente, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (t == null) {
			fuente.sendFailure(Texto.de("&cLa parcela " + p.id() + " ya está libre."));
			return 0;
		}
		if (fuente.getPlayer() == null) {
			fuente.sendFailure(Texto.de("&cSe eliminará todo lo construido en la parcela " + p.id() + ", de " + Parcelas.nombre(t.dueno) + ". Para continuar: parcela admin liberar " + p.id() + " confirmar"));
			return 0;
		}
		confirmar(
			fuente.getPlayer(), "¿Liberar la parcela " + p.id() + "?",
			"&fEs de &6" + Parcelas.nombre(t.dueno) + "&f. Se eliminará &ctodo lo construido&f, incluidos los cofres.\nNo se puede deshacer y las monedas no se devuelven.",
			"No, conservarla", "Sí, eliminarlo todo", "/parcela admin liberar " + p.id() + " confirmar", "/admin parcela " + p.id()
		);
		return 1;
	}

	// ---- Menú ----

	static void registrar(CommandDispatcher<CommandSourceStack> d) {
		d.register(soloAdmin("construir").executes(c -> Comandos.con(c, (j, x) -> Construir.alternar(j))));
		d.register(
			soloAdmin("admin")
				.executes(c -> Comandos.con(c, (j, x) -> inicio(j)))
				.then(literal("jugadores").executes(c -> Comandos.con(c, (j, x) -> jugadores(j, null))))
				.then(literal("buscar").then(resto("nombre").executes(c -> Comandos.con(c, (j, x) -> buscado(j, leer(x, "nombre"))))))
				.then(literal("jugador").then(jugador((j, id) -> ficha(j, id, null))))
				.then(literal("monedas").then(
					jugador((j, id) -> monedas(j, id, null))
						.then(cambio("dar")).then(cambio("quitar")).then(cambio("fijar"))
				))
				.then(literal("sanciones").then(
					jugador((j, id) -> sanciones(j, id))
						.then(sancion("expulsar", "kick %s %s")).then(sancion("dia", "tempban %s 1d %s"))
						.then(literal("siempre").then(resto("motivo").executes(c -> Comandos.con(c, (j, x) -> bloquear(j, StringArgumentType.getString(x, "jugador"), motivo(x))))))
				))
				.then(literal("parcelas").executes(c -> Comandos.con(c, (j, x) -> parcelas(j, null)))
					.then(literal("lista").then(argument("pagina", IntegerArgumentType.integer(1)).executes(c -> Comandos.con(c, (j, x) -> ocupadas(j, IntegerArgumentType.getInteger(x, "pagina")))))))
				.then(literal("aqui").executes(c -> Comandos.con(c, (j, x) -> aqui(j))))
				.then(literal("numero").then(resto("cual").executes(c -> Comandos.con(c, (j, x) -> porNumero(j, leer(x, "cual"))))))
				.then(literal("parcela").then(
					Comandos.numero().executes(c -> Comandos.con(c, (j, x) -> parcela(j, Comandos.cual(x), null)))
						.then(literal("asignar").then(resto("nombre").executes(c -> Comandos.con(c, (j, x) -> asignarDesdeMenu(j, Comandos.cual(x), leer(x, "nombre"))))))
				))
				.then(literal("destrozos").executes(c -> Comandos.con(c, (j, x) -> destrozos(j, null)))
					.then(historial("buscar", "ledger search source:%s range:20 after:1d"))
					.then(historial("hora", "ledger preview rollback source:%s range:20 after:1h"))
					.then(historial("dia", "ledger preview rollback source:%s range:20 after:1d")))
				.then(literal("servidor").executes(c -> Comandos.con(c, (j, x) -> servidor(j, null))))
				.then(literal("anunciar").then(resto("mensaje").executes(c -> Comandos.con(c, (j, x) -> anunciar(j, leer(x, "mensaje"))))))
				.then(literal("guia").executes(c -> Comandos.con(c, (j, x) -> guia(j)))
					.then(argument("apartado", IntegerArgumentType.integer(1, GUIA.size())).executes(c -> Comandos.con(c, (j, x) -> apartado(j, IntegerArgumentType.getInteger(x, "apartado"))))))
		);
	}

	/** Lo escrito en una casilla llega precedido de «=»: así también llega cuando está vacía. */
	private static RequiredArgumentBuilder<CommandSourceStack, String> resto(String nombre) {
		return argument(nombre, StringArgumentType.greedyString());
	}

	private static String leer(CommandContext<CommandSourceStack> c, String nombre) {
		String t = StringArgumentType.getString(c, nombre);
		return (t.startsWith("=") ? t.substring(1) : t).strip();
	}

	private static String motivo(CommandContext<CommandSourceStack> c) {
		String t = leer(c, "motivo");
		return t.isEmpty() ? "Decisión de la administración" : t;
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> jugador(BiConsumer<ServerPlayer, UUID> ventana) {
		return argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES).executes(c -> Comandos.con(c, (j, x) -> {
			UUID id = buscar(x.getSource(), StringArgumentType.getString(x, "jugador"));
			if (id != null) {
				ventana.accept(j, id);
			}
		}));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> cambio(String que) {
		return literal(que).then(resto("cuantas").executes(c -> Comandos.con(c, (j, x) -> {
			UUID id = buscar(x.getSource(), StringArgumentType.getString(x, "jugador"));
			if (id == null) {
				return;
			}
			int n = entero(leer(x, "cuantas"));
			if (n < (que.equals("fijar") ? 0 : 1) || n > TOPE) {
				monedas(j, id, "&cEscribe una cantidad entera, hasta " + TOPE + ".");
				return;
			}
			String hecho = ajustar(id, que, n);
			x.getSource().sendSuccess(() -> Texto.aviso(hecho), true);
			monedas(j, id, hecho);
		})));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> sancion(String nombre, String molde) {
		return literal(nombre).then(resto("motivo").executes(c -> Comandos.con(c, (j, x) -> ejecutar(j, molde.formatted(StringArgumentType.getString(x, "jugador"), motivo(x))))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> historial(String nombre, String molde) {
		return literal(nombre).then(resto("nombre").executes(c -> Comandos.con(c, (j, x) -> {
			UUID id = Parcelas.buscar(leer(x, "nombre"));
			if (id == null) {
				destrozos(j, "&cNo se encuentra a ese jugador. Escribe su nombre completo.");
				return;
			}
			ejecutar(j, molde.formatted(Parcelas.nombre(id)));
			if (!nombre.equals("buscar")) {
				j.sendSystemMessage(
					Texto.aviso("&fCuando veas el resultado, elige: ").append(enChat("&a[Aplicar]", "/ledger preview apply", "&7Deshace los cambios de verdad")).append(" ")
						.append(enChat("&c[Descartar]", "/ledger preview cancel", "&7Lo deja todo como estaba"))
				);
			}
		})));
	}

	/** -1 si no es un número. */
	private static int entero(String t) {
		return t.matches("\\d{1,7}") ? Integer.parseInt(t) : -1;
	}

	private static void ejecutar(ServerPlayer j, String orden) {
		CalvosCraft.servidor().getCommands().performPrefixedCommand(j.createCommandSourceStack(), orden);
	}

	private static void ventana(ServerPlayer j, String titulo, String cuerpo, List<Input> campos, List<ActionButton> botones, String volver, int columnas) {
		abrir(
			j, "&l" + titulo, true, DialogAction.CLOSE, List.of(texto(cuerpo)), campos, botones,
			volver == null ? boton("Cerrar", null, 100, null) : boton("Volver", null, 100, orden(volver)), columnas
		);
	}

	private static void confirmar(ServerPlayer j, String titulo, String cuerpo, String no, String si, String orden, String volver) {
		abrir(
			j, "&c&l" + titulo, true, DialogAction.CLOSE, List.of(texto(cuerpo)), List.of(),
			List.of(boton("&f" + no, null, 220, orden(volver)), boton("&c" + si, null, 220, orden(orden))), null, 1
		);
	}

	private static String con(String aviso, String cuerpo) {
		return aviso == null ? cuerpo : aviso + "\n" + cuerpo;
	}

	private static String libres() {
		return Arrays.stream(Plano.Tamano.values()).map(t -> "&a" + Parcelas.libres(t) + " &f" + t.nombre + "s").collect(Collectors.joining(", "));
	}

	private static void inicio(ServerPlayer j) {
		int hay = CalvosCraft.servidor().getPlayerList().getPlayerCount();
		ventana(
			j, "Administración", "&fConectados: &e" + hay + "\n&fParcelas libres: " + libres() + ".", List.of(),
			List.of(
				boton("&e&lJugadores", "&7Monedas, inventario y sanciones", ANCHO, orden("/admin jugadores")),
				boton("&a&lParcelas", "&7Consultar, asignar y liberar", ANCHO, orden("/admin parcelas")),
				boton("&6&lDestrozos", "&7Ver quién ha sido y deshacerlos", ANCHO, orden("/admin destrozos")),
				boton("&b&lServidor", "&7Anuncios, guardado y tu visibilidad", ANCHO, orden("/admin servidor")),
				boton(
					Construir.activo(j) ? "&c&lDejar de construir" : "&6&lConstruir libremente",
					Construir.activo(j) ? "&7Vuelve a proteger la ciudad de tus cambios" : "&7Construye y rompe en cualquier lugar", ANCHO, orden("/construir")
				),
				boton("&d&lGuía", "&7Cómo se usa cada opción", ANCHO, orden("/admin guia"))
			), null, 2
		);
	}

	private static void jugadores(ServerPlayer j, String aviso) {
		List<String> nombres = CalvosCraft.servidor().getPlayerList().getPlayers().stream().filter(Sesion::iniciada).map(o -> o.getGameProfile().name()).sorted(String.CASE_INSENSITIVE_ORDER).toList();
		// Con el servidor lleno, en una sola columna habría que desplazarse demasiado.
		int columnas = nombres.size() > 5 ? 2 : 1, ancho = columnas == 2 ? ANCHO : 220;
		List<ActionButton> botones = new ArrayList<>();
		botones.add(boton("&e&lBuscar", "&7También vale para quien no está conectado", ancho, orden("admin buscar =$(nombre)")));
		nombres.forEach(n -> botones.add(boton("&f" + n, "&7Abrir su ficha", ancho, orden("/admin jugador " + n))));
		ventana(j, "Jugadores", con(aviso, "&fEscribe un nombre o elige a alguien conectado."), List.of(campo("nombre", "Nombre del jugador")), botones, "/admin", columnas);
	}

	private static void buscado(ServerPlayer j, String nombre) {
		UUID id = Parcelas.buscar(nombre);
		if (id == null) {
			jugadores(j, nombre.isEmpty() ? "&cEscribe un nombre." : "&cNo se encuentra a " + nombre + ". Debe haber entrado al menos una vez.");
		} else {
			ficha(j, id, null);
		}
	}

	private static void ficha(ServerPlayer j, UUID id, String aviso) {
		String n = Parcelas.nombre(id);
		boolean esta = conectado(id) != null, yo = id.equals(j.getUUID());
		List<Plano.Parcela> suyas = Parcelas.de(id);
		String tiene = suyas.isEmpty() ? "ninguna" : suyas.stream().map(p -> p.id() + " (" + p.tamano().nombre + ")").collect(Collectors.joining(", "));
		List<ActionButton> botones = new ArrayList<>();
		botones.add(boton("&eMonedas", "&7Dar, quitar o fijar", ANCHO, orden("/admin monedas " + n)));
		if (!suyas.isEmpty()) {
			botones.add(boton("&aSu parcela", "&7Parcela " + suyas.getLast().id(), ANCHO, orden("/admin parcela " + suyas.getLast().id())));
		}
		if (esta) {
			if (!yo) {
				botones.add(boton("&bIr con " + n, "&7Te lleva a donde está", ANCHO, orden("/tp " + n)));
				botones.add(boton("&bTraer aquí", "&7Lo trae a donde estás", ANCHO, orden("/tphere " + n)));
				botones.add(boton("&fVer inventario", "&7Puedes cambiarlo", ANCHO, orden("/invsee " + n)));
			}
			botones.add(boton("&fCofre de ender", "&7Puedes cambiarlo", ANCHO, orden("/enderchest " + n)));
			botones.add(boton("&aCurar", "&7Recupera toda la vida", ANCHO, orden("/heal " + n)));
		} else {
			botones.add(boton("&bIr a su último lugar", "&7Donde se desconectó", ANCHO, orden("/tpoffline " + n)));
		}
		if (!yo) {
			botones.add(boton("&cSanciones", "&7Silenciar, expulsar o bloquear", ANCHO, orden("/admin sanciones " + n)));
		}
		ventana(
			j, n, con(aviso, (esta ? "&aConectado" : "&7Sin conexión") + "\n&fSaldo: &e" + Parcelas.cuenta(id).monedas + " monedas\n&fParcelas: &a" + tiene), List.of(), botones, "/admin jugadores", 2
		);
	}

	private static void monedas(ServerPlayer j, UUID id, String aviso) {
		String n = Parcelas.nombre(id), base = "admin monedas " + n;
		ventana(
			j, "Monedas de " + n, aviso != null && !aviso.startsWith("&c") ? aviso : con(aviso, "&fSaldo: &e" + Parcelas.cuenta(id).monedas + " monedas"), List.of(campo("cuantas", "Cantidad", 7)),
			List.of(
				boton("&a&lDar", "&7Suma esta cantidad", 100, orden(base + " dar =$(cuantas)")),
				boton("&6&lQuitar", "&7Resta esta cantidad, sin bajar de cero", 100, orden(base + " quitar =$(cuantas)")),
				boton("&b&lFijar", "&7Deja el saldo en esta cantidad", 100, orden(base + " fijar =$(cuantas)"))
			), "/admin jugador " + n, 3
		);
	}

	private static void sanciones(ServerPlayer j, UUID id) {
		String n = Parcelas.nombre(id), base = "admin sanciones " + n;
		List<ActionButton> botones = new ArrayList<>();
		if (conectado(id) != null) {
			botones.add(boton("&eSilenciar 30 minutos", "&7No podrá escribir", ANCHO, orden("/mute " + n + " 30m")));
			botones.add(boton("&eExpulsar", "&7Podrá volver a entrar", ANCHO, orden(base + " expulsar =$(motivo)")));
		}
		botones.add(boton("&cBloquear un día", "&7No podrá entrar", ANCHO, orden(base + " dia =$(motivo)")));
		botones.add(boton("&cBloquear siempre", "&7Pide confirmación", ANCHO, orden(base + " siempre =$(motivo)")));
		botones.add(boton("&aRetirar el silencio", null, ANCHO, orden("/unmute " + n)));
		botones.add(boton("&aRetirar el bloqueo", null, ANCHO, orden("/unban " + n)));
		ventana(j, "Sanciones a " + n, "&fEl jugador verá el motivo al ser expulsado o bloqueado.", List.of(campo("motivo", "Motivo")), botones, "/admin jugador " + n, 2);
	}

	private static void bloquear(ServerPlayer j, String n, String motivo) {
		confirmar(
			j, "¿Bloquear a " + n + "?", "&fNo podrá entrar hasta que retires el bloqueo.\nMotivo: &e" + motivo, "No, cancelar", "Sí, bloquear", "/ban " + n + " " + motivo, "/admin sanciones " + n
		);
	}

	private static void parcelas(ServerPlayer j, String aviso) {
		ventana(
			j, "Parcelas", con(aviso, "&fLibres: " + libres() + "."), List.of(campo("cual", "Número de parcela", 3)),
			List.of(
				boton("&e&lConsultar", null, 220, orden("admin numero =$(cual)")),
				boton("&aLa parcela en la que estoy", null, 220, orden("/admin aqui")),
				boton("&6Parcelas con dueño", null, 220, orden("/admin parcelas lista 1")),
				boton("&bEstado del barrio norte", "&7Sale en el chat", 220, orden("/ampliacion"))
			), "/admin", 1
		);
	}

	private static void porNumero(ServerPlayer j, String t) {
		int n = entero(t);
		if (n < 1 || n > Plano.PARCELAS.size()) {
			parcelas(j, "&cEscribe un número del 1 al " + Plano.PARCELAS.size() + ".");
		} else {
			parcela(j, Plano.PARCELAS.get(n - 1), null);
		}
	}

	private static void aqui(ServerPlayer j) {
		Plano.Parcela p = j.level().dimension() == Level.OVERWORLD ? Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) : null;
		if (p == null) {
			parcelas(j, "&cAhora no estás en ninguna parcela.");
		} else {
			parcela(j, p, null);
		}
	}

	private static void ocupadas(ServerPlayer j, int pagina) {
		List<Plano.Parcela> todas = Plano.PARCELAS.stream().filter(p -> Parcelas.titulo(p.id()) != null)
			.sorted(Comparator.comparing((Plano.Parcela p) -> Parcelas.nombre(Parcelas.titulo(p.id()).dueno), String.CASE_INSENSITIVE_ORDER).thenComparing(Plano.Parcela::id)).toList();
		int paginas = Math.max(1, (todas.size() + POR_PAGINA - 1) / POR_PAGINA), esta = Math.min(pagina, paginas);
		List<ActionButton> botones = new ArrayList<>();
		todas.stream().skip((esta - 1L) * POR_PAGINA).limit(POR_PAGINA)
			.forEach(p -> botones.add(boton("&6" + Parcelas.nombre(Parcelas.titulo(p.id()).dueno) + " &f· " + p.id(), "&7Parcela " + p.id() + ", " + p.tamano().nombre, ANCHO, orden("/admin parcela " + p.id()))));
		if (esta > 1) {
			botones.add(boton("&7Anterior", null, ANCHO, orden("/admin parcelas lista " + (esta - 1))));
		}
		if (esta < paginas) {
			botones.add(boton("&7Siguiente", null, ANCHO, orden("/admin parcelas lista " + (esta + 1))));
		}
		if (botones.isEmpty()) {
			parcelas(j, "&fTodavía no hay parcelas con dueño.");
			return;
		}
		ventana(j, "Parcelas con dueño", "&f" + todas.size() + " en total" + (paginas > 1 ? " · Página " + esta + " de " + paginas : "") + ".", List.of(), botones, "/admin parcelas", 2);
	}

	private static void parcela(ServerPlayer j, Plano.Parcela p, String aviso) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		List<ActionButton> botones = new ArrayList<>();
		List<Input> campos = List.of();
		if (t != null) {
			botones.add(boton("&eFicha de " + Parcelas.nombre(t.dueno), null, 220, orden("/admin jugador " + Parcelas.nombre(t.dueno))));
			botones.add(boton("&bIr a la parcela", "&7Solo desde la ciudad", 220, orden("/parcela ver " + p.id())));
			botones.add(boton("&cLiberar", "&7Elimina todo lo construido. Pide confirmación", 220, orden("/parcela admin liberar " + p.id())));
		} else {
			if (Parcelas.libre(p)) {
				campos = List.of(campo("nombre", "Nombre del nuevo dueño"));
				botones.add(boton("&a&lAsignar", "&7Sin coste para el jugador", 220, orden("admin parcela " + p.id() + " asignar =$(nombre)")));
			}
			botones.add(boton("&bIr a la parcela", "&7Solo desde la ciudad", 220, orden("/parcela ver " + p.id())));
		}
		ventana(j, "Parcela " + p.id(), con(aviso, describir(p)), campos, botones, "/admin parcelas", 1);
	}

	private static void asignarDesdeMenu(ServerPlayer j, Plano.Parcela p, String nombre) {
		UUID id = Parcelas.buscar(nombre);
		String pega = id == null ? "No se encuentra a ese jugador. Debe haber entrado al menos una vez." : pega(id, p);
		if (pega != null) {
			parcela(j, p, "&c" + pega);
			return;
		}
		asignar(j.createCommandSourceStack(), p, nombre);
		parcela(j, p, "&aParcela asignada.");
	}

	private static void destrozos(ServerPlayer j, String aviso) {
		ventana(
			j, "Destrozos", con(aviso, "&fActúa a 20 bloques a tu alrededor. Ve antes al lugar del destrozo."), List.of(campo("nombre", "Nombre del jugador")),
			List.of(
				boton("&eInspeccionar bloques", "&7Haz clic en un bloque para ver quién lo cambió", ANCHO, orden("/ledger inspect on")),
				boton("&eDejar de inspeccionar", null, ANCHO, orden("/ledger inspect off")),
				boton("&fVer sus últimos cambios", "&7Las últimas 24 horas, en el chat", ANCHO, orden("admin destrozos buscar =$(nombre)")),
				boton("&6Vista previa: 1 hora", "&7Muestra cómo quedaría sin sus cambios", ANCHO, orden("admin destrozos hora =$(nombre)")),
				boton("&6Vista previa: 24 horas", "&7Muestra cómo quedaría sin sus cambios", ANCHO, orden("admin destrozos dia =$(nombre)")),
				boton("&aAplicar la vista previa", "&7Deshace los cambios de verdad", ANCHO, orden("/ledger preview apply")),
				boton("&cDescartar la vista previa", "&7Lo deja todo como estaba", ANCHO, orden("/ledger preview cancel"))
			), "/admin", 2
		);
	}

	private static void servidor(ServerPlayer j, String aviso) {
		List<ActionButton> botones = new ArrayList<>();
		botones.add(boton("&e&lAnunciar", "&7Lo ven todos los jugadores", ANCHO, orden("admin anunciar =$(mensaje)")));
		botones.add(boton("&fGuardar el mundo", "&7No es una copia de seguridad", ANCHO, orden("/save-all flush")));
		botones.add(boton("&bHacerme invisible", "&7Los demás dejan de verte", ANCHO, orden("/vanish on")));
		botones.add(boton("&bHacerme visible", null, ANCHO, orden("/vanish off")));
		botones.add(
			Marcador.apagado() ? boton("&aActivar los Juegos del Calvo", "&7Vuelven las partidas cada media hora", ANCHO, orden("/juegos activar"))
				: boton("&6Desactivar los Juegos del Calvo", "&7Termina la partida en curso y no convoca más", ANCHO, orden("/juegos desactivar"))
		);
		// Los dos modos en los que no está; el creativo de parcela no cuenta, porque acaba al salir de ella.
		if (!j.isCreative() || Obra.activa(j)) {
			botones.add(boton("&dModo creativo", "&7En todo el servidor, hasta que lo cambies", ANCHO, orden("/gamemode creative")));
		}
		if (!j.isSpectator()) {
			botones.add(boton("&dModo espectador", "&7Vuela y atraviesa paredes", ANCHO, orden("/gamemode spectator")));
		}
		if (j.isCreative() && !Obra.activa(j) || j.isSpectator()) {
			botones.add(boton("&dModo supervivencia", "&7El modo normal", ANCHO, orden("/gamemode survival")));
		}
		ventana(j, "Servidor", con(aviso, "&fEstas opciones se aplican al momento."), List.of(campo("mensaje", "Mensaje para todos", 200)), botones, "/admin", 2);
	}

	private static void anunciar(ServerPlayer j, String mensaje) {
		if (mensaje.isEmpty()) {
			servidor(j, "&cEscribe un mensaje.");
			return;
		}
		ejecutar(j, "broadcast " + mensaje);
	}

	private static void guia(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		for (int i = 0; i < GUIA.size(); i++) {
			botones.add(boton("&f" + GUIA.get(i)[0], null, 220, orden("/admin guia " + (i + 1))));
		}
		ventana(j, "Guía de administración", "&fEl menú se abre con &e/admin &fo desde &e/ayuda&f. Solo lo ven los administradores.", List.of(), botones, "/admin", 1);
	}

	private static void apartado(ServerPlayer j, int n) {
		String[] a = GUIA.get(n - 1);
		ventana(
			j, a[0], a[1], List.of(), List.of(n < GUIA.size() ? boton("&eSiguiente: " + GUIA.get(n)[0], null, 220, orden("/admin guia " + (n + 1))) : boton("&eAbrir el menú", null, 220, orden("/admin"))),
			"/admin guia", 1
		);
	}
}
