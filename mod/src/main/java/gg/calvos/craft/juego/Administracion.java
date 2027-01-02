package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.abrir;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.campo;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.deJugador;
import static gg.calvos.craft.juego.Ventanas.grupo;
import static gg.calvos.craft.juego.Ventanas.principal;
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
import gg.calvos.craft.Copias;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.juego.Ventanas.Cifra;
import java.lang.management.ManagementFactory;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.players.UserBanList;
import net.minecraft.server.players.UserBanListEntry;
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
	private static final int REGALO = 10_000;
	/** Sin las que se confunden al leerlas o dictarlas. */
	private static final String LETRAS = "abcdefghjkmnpqrstuvwxyz23456789";
	private static final boolean MUSICA = FabricLoader.getInstance().isModLoaded("audioplayer");
	private static final SecureRandom AZAR = new SecureRandom();
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm");
	private static final int ANCHO = 150;

	/** Los apartados de la guía: título, texto e icono. */
	private static final List<String[]> GUIA = List.of(
		new String[] {"Monedas", """
			&fAbre &eJugadores&f, elige uno y pulsa &eMonedas&f. Escribe la cantidad y elige qué hacer con ella.
			&aDar &fla suma a su saldo, &6Quitar &fla resta sin bajar de cero y &bFijar &fdeja el saldo en esa cantidad.

			&7También puedes escribir:
			&e/monedas ver Nick
			&e/monedas dar Nick 500
			&e/monedas quitar Nick 200
			&e/monedas fijar Nick 1000
			&e/monedas semana &fmuestra cuántas se han ganado y en qué se gastan""", "calvoscraft:premio_monedas"},
		new String[] {"Parcelas", """
			&fEn &eParcelas &fves cuántas quedan libres y de quién es cada una.
			&aAsignar &fentrega una parcela libre sin cobrarla, aunque el jugador no esté conectado. Cada jugador puede tener una de cada tamaño.
			&cLiberar &felimina todo lo construido. No se puede deshacer y pide confirmación.

			&7También puedes escribir:
			&e/parcela admin info 12
			&e/parcela admin asignar 12 Nick
			&e/parcela admin liberar 12""", "grass_block"},
		new String[] {"Jugadores y sanciones", """
			&fEn la ficha de un jugador puedes ir a donde está, traerlo, enviarlo a la plaza, ver su inventario y curarlo.
			&dContraseña nueva &fcrea una provisional para quien ha olvidado la suya.
			&eExpulsar &flo desconecta, pero puede volver a entrar.
			&eSilenciar &fle impide escribir durante 30 minutos.
			&cBloquear &fle impide entrar, un día o hasta que retires el bloqueo. En &eJugadores → Bloqueados &fves la lista y los motivos.

			&7También puedes escribir:
			&e/kick Nick Motivo
			&e/mute Nick 30m
			&e/tempban Nick 1d Motivo
			&e/unban Nick
			&e/clear Nick &fvacía su inventario
			&e/clear deshacer Nick &fdevuelve cada objeto a su hueco""", "name_tag"},
		new String[] {"Recuento", """
			&fEn &eRecuento &fves cuántas personas distintas entran, con qué juegan y qué parcelas quedan. Quien ha unido sus cuentas de Java y Bedrock cuenta una sola vez.
			&eCuántos vuelven &freúne a los jugadores nuevos por la semana en que llegaron. &aAl día siguiente &fson los que entraron el día después del primero, y &aA la semana&f, los que entraron entre 7 y 13 días después.
			&ePrimeros pasos &fmuestra qué sellos del pasaporte consiguen los jugadores nuevos. Si casi nadie logra uno, conviene revisarlo.
			&eA qué horas &fseñala cuándo hay más gente a la vez.""", "target"},
		new String[] {"Deshacer destrozos", """
			&f1. Ve al lugar del destrozo y abre &eDestrozos&f.
			&f2. Pulsa &eInspeccionar bloques &fy haz clic en uno: verás quién lo cambió.
			&f3. Escribe el nombre del jugador y elige cómo quedaría: &eSin su última hora &fo &eSin su último día&f. Solo tú ves el resultado.
			&f4. Si es correcto, pulsa &aAplicar&f. Si no, &cDescartar&f.

			&7Actúa a 20 bloques a tu alrededor. El historial guarda 60 días.""", "tnt"},
		new String[] {"Construir en la zona protegida", """
			&fLa ciudad y los 64 bloques que la rodean están protegidos: nadie construye ni rompe en ellos, salvo en su parcela.
			&fEn &eMi modo &fo con &e/construir &ftienes permiso en cualquier lugar, también en las parcelas de otros. Repítelo para retirarlo.
			&fMientras está activo, un texto en la parte superior te lo recuerda. Se desactiva al salir del servidor y al entrar en el modo creativo de una parcela.

			&7Con un hacha se tala el árbol entero: agáchate para quitar un solo tronco.""", "bricks"},
		new String[] {"Servidor", """
			&eAnunciar &fmuestra un mensaje a todos los jugadores.
			&eEstado &findica si el servidor va fluido, la memoria y la última copia.
			&eCerrar el servidor &fsolo deja entrar a los administradores, por ejemplo durante un cambio grande.
			&eCanciones &fmuestra las que han subido los jugadores, primero las que suenan ahora. Puedes retirar una, quitar a un jugador el permiso para subir más o cerrar las subidas para todos.
			&eGuardar el mundo &fescribe en el disco lo que haya pendiente. No es una copia de seguridad: las copias se hacen desde el volumen &b/data &fdel alojamiento.""", "command_block"},
		new String[] {"Mi modo", """
			&eModo creativo &fvale en todo el servidor y se mantiene hasta que lo cambies. Al volver a supervivencia conservas lo que lleves encima, también lo creado.
			&eEspectador &fte permite volar y atravesar paredes.
			&eInvisible &fte oculta de los demás jugadores hasta que lo desactives o salgas del servidor.""", "ender_eye"},
		new String[] {"Administradores", """
			&fHay dos rangos:
			&eAdministrador&f: usa todo el panel, salvo este apartado.
			&6★ Principal&f: además, nombra y retira a los demás y ve el registro.

			&fPara nombrar a alguien, abre &eAdministradores&f, escribe su nombre y pulsa &aNombrar administrador&f. Para retirarlo, elígelo en la lista.
			&fEl &eRegistro &fguarda las últimas 500 acciones: quién, qué y cuándo.

			&7Nadie puede retirarse a sí mismo. Los nombres de la variable ADMINS del servidor son siempre principales. &e/op Nick &7nombra directamente a un principal: es mejor hacerlo desde el panel.""", "calvoscraft:gorro_corona"}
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

	static MutableComponent enChat(String texto, String orden, String ayuda) {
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
			UUID id = conMonedas(c.getSource(), StringArgumentType.getString(c, "jugador"));
			if (id == null) {
				return 0;
			}
			c.getSource().sendSuccess(() -> Texto.aviso("&f" + Parcelas.nombre(id) + " tiene &e¤" + Parcelas.cuenta(id).monedas), false);
			return 1;
		}));
	}

	static LiteralArgumentBuilder<CommandSourceStack> ajuste(String nombre) {
		return soloAdmin(nombre).then(
			argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES)
				.then(argument("cuantas", IntegerArgumentType.integer(nombre.equals("fijar") ? 0 : 1, TOPE)).executes(c -> {
					UUID id = conMonedas(c.getSource(), StringArgumentType.getString(c, "jugador"));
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
			fuente.sendFailure(Texto.de("&c" + Parcelas.ausente(nombre)));
		}
		return id;
	}

	/** Para ver o cambiar un saldo: el de la cuenta con la que juega. */
	static UUID conMonedas(CommandSourceStack fuente, String nombre) {
		UUID id = buscar(fuente, nombre);
		return id == null ? null : Cuentas.titular(id);
	}

	/** @return qué ha cambiado, para quien lo ha pedido */
	private static String ajustar(UUID id, String que, int cuantas) {
		String nombre = Parcelas.nombre(id);
		int antes = Parcelas.cuenta(id).monedas;
		if (que.equals("dar")) {
			Parcelas.anotar("Entregadas por administradores", cuantas);
			Comandos.ingresar(id, cuantas, "El servidor");
			asentar(id);
			return "&fEl saldo de " + nombre + " pasa de &e¤" + Texto.numero(antes) + " &fa &e¤" + Texto.numero(antes + cuantas) + "&f.";
		}
		int queda = que.equals("fijar") ? cuantas : Math.max(0, antes - cuantas);
		Parcelas.anotar("Ajustadas por administradores", queda - antes);
		Parcelas.cambiar(id, c -> c.monedas = queda);
		asentar(id);
		ServerPlayer otro = conectado(id);
		if (otro != null && queda != antes) {
			otro.sendSystemMessage(Texto.aviso("&fUn administrador ha ajustado tu saldo. Ahora tienes &e¤" + Texto.numero(queda) + "&f."));
		}
		return "&fEl saldo de " + nombre + " pasa de &e¤" + Texto.numero(antes) + " &fa &e¤" + Texto.numero(queda) + "&f.";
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
		String otros = t.permisos.isEmpty() ? "nadie más" : t.permisos.stream().map(Parcelas::nombre).sorted().collect(Collectors.joining(", "));
		return que + "de &6" + Parcelas.nombre(t.dueno) + "&f. También construye: &7" + otros + "&f.";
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
			fuente.sendFailure(Texto.de("&cSe eliminarán todas las construcciones de la parcela " + p.id() + ", de " + Parcelas.nombre(t.dueno) + ". Para continuar: parcela admin liberar " + p.id() + " confirmar"));
			return 0;
		}
		confirmar(
			fuente.getPlayer(), "¿Liberar la parcela " + p.id() + "?",
			"&fEs de &6" + Parcelas.nombre(t.dueno) + "&f. Se eliminarán &clas construcciones&f, incluidos los cofres.\nNo se puede deshacer y las monedas no se devuelven.",
			"No, conservarla", "&cSí, eliminar el contenido", "/parcela admin liberar " + p.id() + " confirmar", "/admin parcela " + p.id()
		);
		return 1;
	}

	// ---- Menú ----

	private static LiteralArgumentBuilder<CommandSourceStack> cancion(String nombre, BiConsumer<ServerPlayer, String> hacer) {
		return literal(nombre).then(argument("cancion", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> hacer.accept(j, StringArgumentType.getString(x, "cancion")))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> musica() {
		return literal("musica").executes(c -> Comandos.con(c, (j, x) -> Canciones.lista(j, 1, null)))
			.then(argument("pagina", IntegerArgumentType.integer(1)).executes(c -> Comandos.con(c, (j, x) -> Canciones.lista(j, IntegerArgumentType.getInteger(x, "pagina"), null))))
			.then(literal("abrir").executes(c -> Comandos.con(c, (j, x) -> Canciones.cerrar(j, false))))
			.then(literal("cerrar").executes(c -> Comandos.con(c, (j, x) -> Canciones.cerrar(j, true))))
			.then(cancion("cancion", (j, id) -> Canciones.ficha(j, id, null)))
			.then(cancion("vetar", (j, id) -> Canciones.vetar(j, id, true)))
			.then(cancion("permitir", (j, id) -> Canciones.vetar(j, id, false)))
			.then(literal("retirar").then(
				argument("cancion", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> Canciones.retirar(j, StringArgumentType.getString(x, "cancion"), false)))
					.then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> Canciones.retirar(j, StringArgumentType.getString(x, "cancion"), true))))
			));
	}

	static void registrar(CommandDispatcher<CommandSourceStack> d) {
		if (MUSICA) {
			// Se une a la de abajo.
			d.register(soloAdmin("admin").then(musica()));
		}
		d.register(soloAdmin("construir").executes(c -> Comandos.con(c, (j, x) -> Construir.alternar(j))));
		d.register(
			soloAdmin("admin")
				.executes(c -> Comandos.con(c, (j, x) -> inicio(j)))
				.then(literal("jugadores").executes(c -> Comandos.con(c, (j, x) -> jugadores(j, null))))
				.then(literal("buscar").then(resto("nombre").executes(c -> Comandos.con(c, (j, x) -> buscado(j, leer(x, "nombre"))))))
				.then(literal("jugador").then(jugador((j, id) -> ficha(j, id, null))))
				.then(literal("monedas").then(
					jugador((j, id) -> monedas(j, Cuentas.titular(id), null))
						.then(cambio("dar")).then(cambio("quitar")).then(cambio("fijar"))
				))
				.then(literal("sanciones").then(
					jugador((j, id) -> sanciones(j, id))
						.then(sancion("expulsar", "Expulsar", "Podrá volver a entrar.", "kick %s %s")).then(sancion("dia", "Bloquear un día", "No podrá entrar durante un día.", "tempban %s 1d %s"))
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
				.then(literal("bloqueados").executes(c -> Comandos.con(c, (j, x) -> bloqueados(j, null))))
				.then(literal("desbloquear").then(
					argument("nombre", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> desbloquear(j, leer(x, "nombre"), false)))
						.then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> desbloquear(j, leer(x, "nombre"), true))))
				))
				.then(literal("plaza").then(jugador((j, id) -> plaza(j, id))))
				.then(literal("clave").then(jugador((j, id) -> clave(j, id, false)).then(seguro((j, id) -> clave(j, id, true)))))
				.then(literal("economia").executes(c -> Comandos.con(c, (j, x) -> economia(j, null))))
				.then(literal("recuento").executes(c -> Comandos.con(c, (j, x) -> Recuento.abrir(j)))
					.then(literal("vuelven").executes(c -> Comandos.con(c, (j, x) -> Recuento.vuelven(j))))
					.then(literal("pasos").executes(c -> Comandos.con(c, (j, x) -> Recuento.pasos(j))))
					.then(literal("horas").executes(c -> Comandos.con(c, (j, x) -> Recuento.horas(j)))))
				.then(literal("regalar")
					.then(literal("confirmar").then(resto("cuantas").executes(c -> Comandos.con(c, (j, x) -> regalar(j, leer(x, "cuantas"), true)))))
					.then(resto("cuantas").executes(c -> Comandos.con(c, (j, x) -> regalar(j, leer(x, "cuantas"), false)))))
				.then(literal("modo").executes(c -> Comandos.con(c, (j, x) -> modo(j))))
				.then(literal("estado").executes(c -> Comandos.con(c, (j, x) -> estado(j))))
				// También desde la consola: conectar el servidor con Ivy no necesita entrar en el juego.
				.then(literal("discord").executes(c -> {
					if (c.getSource().getPlayer() != null) {
						discord(c.getSource().getPlayer(), null);
					} else {
						c.getSource().sendSystemMessage(Texto.aviso("&fIvy: " + Central.comoVa()));
					}
					return 1;
				}).then(resto("codigo").executes(c -> {
					conectar(c.getSource(), leer(c, "codigo"));
					return 1;
				})))
				.then(literal("tiempo").executes(c -> Comandos.con(c, (j, x) -> tiempo(j))))
				.then(literal("entrada")
					.then(literal("abrir").executes(c -> Comandos.con(c, (j, x) -> entrada(j, false, true))))
					.then(literal("cerrar").executes(c -> Comandos.con(c, (j, x) -> entrada(j, true, false)))
						.then(literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> entrada(j, true, true))))))
				.then(soloPrincipal("administradores").executes(c -> Comandos.con(c, (j, x) -> Administradores.lista(j, null))))
				.then(soloPrincipal("administrador").then(jugador((j, id) -> Administradores.detalle(j, id, null))))
				.then(soloPrincipal("nombrar").then(resto("nombre").executes(c -> Comandos.con(c, (j, x) -> Administradores.nombrar(j, leer(x, "nombre"))))))
				.then(soloPrincipal("rango").then(jugador((j, id) -> Administradores.detalle(j, id, null)).then(rango("principal")).then(rango("administrador")).then(rango("ninguno"))))
				.then(soloPrincipal("registro").executes(c -> Comandos.con(c, (j, x) -> Administradores.registro(j, 1)))
					.then(argument("pagina", IntegerArgumentType.integer(1)).executes(c -> Comandos.con(c, (j, x) -> Administradores.registro(j, IntegerArgumentType.getInteger(x, "pagina"))))))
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

	private static LiteralArgumentBuilder<CommandSourceStack> soloPrincipal(String nombre) {
		return literal(nombre).requires(Commands.hasPermission(Commands.LEVEL_OWNERS));
	}

	/** «confirmar», detrás del nombre de un jugador. */
	private static LiteralArgumentBuilder<CommandSourceStack> seguro(BiConsumer<ServerPlayer, UUID> hacer) {
		return literal("confirmar").executes(c -> Comandos.con(c, (j, x) -> {
			UUID id = buscar(x.getSource(), StringArgumentType.getString(x, "jugador"));
			if (id != null) {
				hacer.accept(j, id);
			}
		}));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> rango(String cual) {
		return literal(cual).executes(c -> Comandos.con(c, (j, x) -> {
			UUID id = buscar(x.getSource(), StringArgumentType.getString(x, "jugador"));
			if (id != null) {
				Administradores.rango(j, id, cual, false);
			}
		})).then(seguro((j, id) -> Administradores.rango(j, id, cual, true)));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> cambio(String que) {
		return literal(que).then(resto("cuantas").executes(c -> Comandos.con(c, (j, x) -> {
			UUID id = conMonedas(x.getSource(), StringArgumentType.getString(x, "jugador"));
			if (id == null) {
				return;
			}
			int n = entero(leer(x, "cuantas"));
			if (n < (que.equals("fijar") ? 0 : 1) || n > TOPE) {
				monedas(j, id, "&cEscribe una cantidad entera, hasta " + Texto.numero(TOPE) + ".");
				return;
			}
			String hecho = ajustar(id, que, n);
			Administradores.apuntar(j, "/monedas " + que + " " + Parcelas.nombre(id) + " " + n);
			x.getSource().sendSuccess(() -> Texto.aviso(hecho), true);
			monedas(j, id, "&a" + hecho.replaceAll("&.", ""));
		})));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> sancion(String nombre, String que, String efecto, String molde) {
		return literal(nombre).then(resto("motivo").executes(c -> Comandos.con(c, (j, x) -> {
			String n = StringArgumentType.getString(x, "jugador");
			confirmar(j, "¿Seguro?", "&f" + que + " a &e" + n + "&f. " + efecto + "\nMotivo: &e" + motivo(x), "No, cancelar", "&cSí, " + que.toLowerCase(), "/" + molde.formatted(n, motivo(x)), "/admin sanciones " + n);
		})));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> historial(String nombre, String molde) {
		return literal(nombre).then(resto("nombre").executes(c -> Comandos.con(c, (j, x) -> {
			UUID id = Parcelas.buscar(leer(x, "nombre"));
			if (id == null) {
				destrozos(j, "&c" + Parcelas.ausente(leer(x, "nombre")));
				return;
			}
			ejecutar(j, molde.formatted(Parcelas.nombre(id)));
			if (!nombre.equals("buscar")) {
				j.sendSystemMessage(
					Texto.aviso("&fCuando veas el resultado, elige: ").append(enChat("&a[Aplicar]", "/ledger preview apply", "&7Deshace los cambios de verdad")).append(" ")
						.append(enChat("&c[Descartar]", "/ledger preview cancel", "&7Cancela la vista previa"))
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

	static void ventana(ServerPlayer j, String titulo, String cuerpo, List<Input> campos, List<ActionButton> botones, String volver, int columnas) {
		ventana(j, titulo, Arrays.stream(cuerpo.split(SEPARA)).map(Ventanas::texto).toList(), campos, botones, volver, columnas);
	}

	static void ventana(ServerPlayer j, String titulo, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, String volver, int columnas) {
		abrir(j, "&l" + titulo, true, DialogAction.CLOSE, cuerpo, campos, botones, volver == null ? boton("Cerrar", null, 100, null) : boton("Volver", null, 100, orden(volver)), columnas);
	}

	/** El «sí» sale en rojo si empieza por «&c»: solo cuando borra, retira o sanciona. */
	static void confirmar(ServerPlayer j, String titulo, String cuerpo, String no, String si, String orden, String volver) {
		// Los botones de administración solo atienden a quien administra: los demás ejecutan la orden ellos mismos.
		boolean administra = puede(j);
		ActionButton hacer = boton(si, null, 150, administra ? orden(orden) : Ventanas.orden(orden));
		abrir(
			j, "&l" + titulo, true, DialogAction.CLOSE, List.of(texto(cuerpo)), List.of(),
			List.of(boton(no, null, 150, administra ? orden(volver) : Ventanas.orden(volver)), si.startsWith("&c") ? hacer : principal(hacer)), null, 2
		);
	}

	/** Entre lo que acaba de pasar y lo de siempre: son dos textos aparte. */
	private static final String SEPARA = "\f";

	static String con(String aviso, String cuerpo) {
		return aviso == null ? cuerpo : aviso + SEPARA + cuerpo;
	}

	/** Lo que acaba de pasar, si ha pasado algo, y después lo de siempre. */
	static List<DialogBody> cuerpo(String aviso, DialogBody... resto) {
		List<DialogBody> l = new ArrayList<>();
		if (aviso != null) {
			l.add(texto(aviso));
		}
		l.addAll(List.of(resto));
		return l;
	}

	@SafeVarargs
	private static List<ActionButton> varios(List<ActionButton>... l) {
		return Arrays.stream(l).flatMap(List::stream).toList();
	}

	static Cifra libres(Plano.Tamano t) {
		return new Cifra(switch (t) {
			case PEQUENA -> "Pequeñas libres";
			case MEDIANA -> "Medianas libres";
			case GRANDE -> "Grandes libres";
		}, "" + Parcelas.libres(t));
	}

	private static void inicio(ServerPlayer j) {
		int hay = CalvosCraft.servidor().getPlayerList().getPlayerCount();
		List<ActionButton> botones = new ArrayList<>(List.of(
			deJugador(j.getGameProfile().name(), "&lJugadores", "&7Monedas, inventario y sanciones", ANCHO, orden("/admin jugadores")),
			boton("grass_block", "&lParcelas", "&7Consultar, asignar y liberar", ANCHO, orden("/admin parcelas")),
			boton("calvoscraft:premio_monedas", "&lMonedas", "&7Balance del servidor y regalos", ANCHO, orden("/admin economia")),
			boton("target", "&lRecuento", "&7Cuántos entran y cuántos vuelven", ANCHO, orden("/admin recuento")),
			boton("tnt", "&lDestrozos", "&7Ver quién ha sido y deshacerlos", ANCHO, orden("/admin destrozos")),
			boton("command_block", "&lServidor", "&7Estado, anuncios, hora y tiempo", ANCHO, orden("/admin servidor")),
			boton("ender_eye", "&lMi modo", "&7Construir, creativo e invisible", ANCHO, orden("/admin modo")),
			Ventanas.con(boton("&lDiscord", "&7La conexión con Ivy", ANCHO, orden("/admin discord")), "imagen=discord")
		));
		if (Administradores.principal(j)) {
			botones.add(boton("calvoscraft:gorro_corona", "&lAdministradores", "&7Nombrar, retirar y ver el registro", ANCHO, orden("/admin administradores")));
		}
		botones.add(boton("written_book", "&lGuía", "&7Cómo se usa cada opción", ANCHO, orden("/admin guia")));
		List<DialogBody> cuerpo = new ArrayList<>();
		if (Administradores.cerrado()) {
			cuerpo.add(texto("&cEl servidor está cerrado: solo entran administradores."));
		}
		cuerpo.add(cifras(
			new Cifra("Conectados", hay + " de " + CalvosCraft.servidor().getPlayerList().getMaxPlayers()), libres(Plano.Tamano.PEQUENA), libres(Plano.Tamano.MEDIANA), libres(Plano.Tamano.GRANDE)
		));
		abrir(j, Marca.poner(Texto.de("&lAdministración"), "inicio"), true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), 2);
	}

	/** La conexión con Ivy, que publica las novedades, avisa por privado y vincula las cuentas de Discord. */
	private static void discord(ServerPlayer j, String aviso) {
		boolean falta = !Central.conectada();
		List<ActionButton> botones = new ArrayList<>();
		if (falta) {
			botones.add(principal(boton("&a&lConectar", null, ANCHO, orden("admin discord =$(codigo)"))));
		}
		ventana(
			j, "Conexión con Discord", con(aviso, "&fIvy: " + Central.comoVa() + (falta ? "\n\n&fEn Discord, escribe &e!calvoscraft&f, pulsa «Conectar con el juego» y copia aquí el código." : "")),
			falta ? List.of(campo("codigo", "Código de Ivy")) : List.of(), botones, "/admin", 1
		);
	}

	private static void conectar(CommandSourceStack quien, String codigo) {
		Central.emparejar(codigo, fallo -> {
			String dice = fallo != null ? "&c" + fallo : "&aEl juego ya está conectado con Ivy.";
			CalvosCraft.LOG.info("Conexión con Ivy pedida por {}: {}", quien.getTextName(), fallo == null ? "conectado" : fallo);
			ServerPlayer j = quien.getPlayer();
			if (j == null) {
				quien.sendSystemMessage(Texto.aviso(dice));
			} else if (!j.hasDisconnected()) {
				discord(j, dice);
			}
		});
	}

	private static void jugadores(ServerPlayer j, String aviso) {
		List<ActionButton> botones = new ArrayList<>();
		botones.add(principal(boton("spyglass", "Buscar", "&7También a quien no está conectado", ANCHO, orden("admin buscar =$(nombre)"))));
		botones.add(boton("iron_door", "Bloqueados", "&7Quién no puede entrar y por qué", ANCHO, orden("/admin bloqueados")));
		CalvosCraft.servidor().getPlayerList().getPlayers().stream().filter(Sesion::iniciada).sorted(Comparator.comparing((ServerPlayer o) -> o.getGameProfile().name(), String.CASE_INSENSITIVE_ORDER)).forEach(o -> {
			String n = o.getGameProfile().name();
			botones.add(deJugador(n, n, "&7" + (o == j ? "Tú" : Administradores.esAdmin(o.getUUID()) ? "Administrador" : "Jugador") + " · ¤" + Texto.numero(Parcelas.cuenta(o.getUUID()).monedas), ANCHO, orden("/admin jugador " + n)));
		});
		ventana(j, "Jugadores", con(aviso, "&fEscribe un nombre o elige a alguien conectado."), List.of(campo("nombre", "Nombre del jugador")), botones, "/admin", 2);
	}

	private static void buscado(ServerPlayer j, String nombre) {
		UUID id = Parcelas.buscar(nombre);
		if (id == null) {
			jugadores(j, nombre.isEmpty() ? "&cEscribe un nombre." : "&c" + Parcelas.ausente(nombre));
		} else {
			ficha(j, id, null);
		}
	}

	private static void ficha(ServerPlayer j, UUID id, String aviso) {
		String n = Parcelas.nombre(id);
		boolean esta = conectado(id) != null, yo = id.equals(j.getUUID());
		List<Plano.Parcela> suyas = Parcelas.de(id);
		List<ActionButton> lugar = new ArrayList<>(), objetos = new ArrayList<>(), cuenta = new ArrayList<>(), botones = new ArrayList<>();
		cuenta.add(boton("calvoscraft:premio_monedas", "Monedas", "&7Dar, quitar o fijar", ANCHO, orden("/admin monedas " + n)));
		if (esta) {
			if (!yo) {
				lugar.add(boton("ender_pearl", "Ir a su lado", "&7Donde está ahora", ANCHO, orden("/tp " + n)));
				lugar.add(boton("lead", "Traer aquí", "&7Aparece a tu lado", ANCHO, orden("/tphere " + n)));
				lugar.add(boton("bell", "Enviar a la plaza", "&7Si no puede moverse", ANCHO, orden("/admin plaza " + n)));
				objetos.add(boton("chest", "Inventario", "&7Puedes cambiarlo", ANCHO, orden("/invsee " + n)));
			}
			objetos.add(boton("ender_chest", "Cofre de ender", "&7Puedes cambiarlo", ANCHO, orden("/enderchest " + n)));
			objetos.add(boton("golden_apple", "Curar", "&7Recupera toda la vida", ANCHO, orden("/heal " + n)));
		} else {
			lugar.add(boton("recovery_compass", "Último lugar", "&7Ir a donde se desconectó", ANCHO, orden("/tpoffline " + n)));
		}
		if (puedeClave(j, id)) {
			cuenta.add(boton("tripwire_hook", "Contraseña nueva", "&7Si la ha olvidado", ANCHO, orden("/admin clave " + n)));
		}
		if (!yo && !Administradores.esPrincipal(id)) {
			cuenta.add(boton("barrier", "&cSanciones", "&7Silenciar, expulsar o bloquear", ANCHO, orden("/admin sanciones " + n)));
		}
		botones.addAll(grupo("Dónde está", lugar));
		botones.addAll(grupo("Objetos y vida", objetos));
		botones.addAll(grupo("Cuenta", cuenta));
		botones.addAll(grupo("Parcelas", suyas.stream().limit(4).map(p -> boton("grass_block", "Parcela " + p.id(), "&7" + mayuscula(p.tamano().nombre) + ", de " + p.lado() + "×" + p.lado(), ANCHO, orden("/admin parcela " + p.id()))).toList()));
		ventana(
			j, n, cuerpo(aviso, cifras(
				new Cifra("Estado", esta ? "Conectado" : "Sin conexión"), new Cifra("Monedas", Texto.numero(Parcelas.cuenta(id).monedas)), new Cifra("Parcelas", suyas.isEmpty() ? "Ninguna" : "" + suyas.size())
			)), List.of(), botones, "/admin jugadores", 2
		);
	}

	static String mayuscula(String t) {
		return t.substring(0, 1).toUpperCase(Locale.ROOT) + t.substring(1);
	}

	private static void monedas(ServerPlayer j, UUID id, String aviso) {
		String n = Parcelas.nombre(id), base = "admin monedas " + n;
		ventana(
			j, "Monedas de " + n, cuerpo(aviso, cifras(new Cifra("Saldo actual", Texto.numero(Parcelas.cuenta(id).monedas)))), List.of(campo("cuantas", "Cantidad", 7)),
			List.of(
				principal(boton("Dar", "&7Suma la cantidad", 100, orden(base + " dar =$(cuantas)"))),
				boton("Quitar", "&7Resta, sin bajar de cero", 100, orden(base + " quitar =$(cuantas)")),
				boton("Fijar", "&7Deja ese saldo exacto", 100, orden(base + " fijar =$(cuantas)"))
			), "/admin jugador " + n, 3
		);
	}

	private static void sanciones(ServerPlayer j, UUID id) {
		String n = Parcelas.nombre(id), base = "admin sanciones " + n;
		List<ActionButton> botones = new ArrayList<>();
		if (conectado(id) != null) {
			botones.add(boton("note_block", "&cSilenciar", "&7No podrá escribir en 30 minutos", ANCHO, orden("/mute " + n + " 30m")));
			botones.add(boton("oak_door", "&cExpulsar", "&7Podrá volver a entrar", ANCHO, orden(base + " expulsar =$(motivo)")));
		}
		botones.add(boton("clock", "&cBloquear un día", "&7No podrá entrar", ANCHO, orden(base + " dia =$(motivo)")));
		botones.add(boton("barrier", "&cBloquear siempre", "&7Hasta que lo retires", ANCHO, orden(base + " siempre =$(motivo)")));
		botones.add(boton("bell", "Retirar el silencio", "&7Podrá volver a escribir", ANCHO, orden("/unmute " + n)));
		botones.add(boton("iron_door", "Retirar el bloqueo", "&7Podrá volver a entrar", ANCHO, orden("/unban " + n)));
		ventana(j, "Sanciones a " + n, "&fEl jugador verá el motivo al ser expulsado o bloqueado.", List.of(campo("motivo", "Motivo")), botones, "/admin jugador " + n, 2);
	}

	private static void bloquear(ServerPlayer j, String n, String motivo) {
		confirmar(
			j, "¿Seguro que quieres bloquear a " + n + "?", "&fNo podrá entrar hasta que retires el bloqueo.\nMotivo: &e" + motivo, "No, cancelar", "&cSí, bloquear", "/ban " + n + " " + motivo, "/admin sanciones " + n
		);
	}

	private static void parcelas(ServerPlayer j, String aviso) {
		ventana(
			j, "Parcelas", cuerpo(aviso, cifras(libres(Plano.Tamano.PEQUENA), libres(Plano.Tamano.MEDIANA), libres(Plano.Tamano.GRANDE))), List.of(campo("cual", "Número de parcela", 3)),
			List.of(
				principal(boton("spyglass", "Consultar", "&7La del número que escribas", ANCHO, orden("admin numero =$(cual)"))),
				boton("compass", "Donde estoy", "&7La parcela que pisas ahora", ANCHO, orden("/admin aqui")),
				boton("oak_sign", "Con dueño", "&7Todas, ordenadas por jugador", ANCHO, orden("/admin parcelas lista 1")),
				boton("filled_map", "Barrio norte", "&7Su estado, en el chat", ANCHO, orden("/ampliacion"))
			), "/admin", 2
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
		if (todas.isEmpty()) {
			parcelas(j, "&fTodavía no hay parcelas con dueño.");
			return;
		}
		todas.stream().skip((esta - 1L) * POR_PAGINA).limit(POR_PAGINA).forEach(p -> {
			String n = Parcelas.nombre(Parcelas.titulo(p.id()).dueno);
			botones.add(deJugador(n, n, "&7Parcela " + p.id() + ", " + p.tamano().nombre, ANCHO, orden("/admin parcela " + p.id())));
		});
		if (esta > 1) {
			botones.add(Ventanas.con(boton("Anterior", null, ANCHO, orden("/admin parcelas lista " + (esta - 1))), "anterior"));
		}
		if (esta < paginas) {
			botones.add(Ventanas.con(boton("Siguiente", null, ANCHO, orden("/admin parcelas lista " + (esta + 1))), "siguiente"));
		}
		String cuantas = todas.size() + (todas.size() == 1 ? " parcela" : " parcelas");
		abrir(
			j, Marca.poner(Texto.de("&lParcelas con dueño"), paginas > 1 ? "v=1;pagina=" + esta + "/" + paginas + ";cuantos=" + cuantas : "v=1"), true, DialogAction.CLOSE,
			List.of(), List.of(), botones, boton("Volver", null, 100, orden("/admin parcelas")), 2
		);
	}

	private static void parcela(ServerPlayer j, Plano.Parcela p, String aviso) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		List<ActionButton> botones = new ArrayList<>();
		List<Input> campos = List.of();
		List<DialogBody> cuerpo = cuerpo(aviso, cifras(
			new Cifra("Estado", t != null ? t.venta > 0 ? "En venta" : "Con dueño" : Parcelas.libre(p) ? "Libre" : "No disponible"), new Cifra("Tamaño", mayuscula(p.tamano().nombre)), new Cifra("Medidas", p.lado() + "×" + p.lado())
		));
		if (t != null) {
			String n = Parcelas.nombre(t.dueno);
			cuerpo.add(texto("&fPueden construir en ella: &e" + (t.permisos.isEmpty() ? "solo su dueño" : t.permisos.stream().map(Parcelas::nombre).sorted().collect(Collectors.joining(", "))) + "&f."));
			botones.add(deJugador(n, n, "&7Dueño · Abrir su ficha", ANCHO, orden("/admin jugador " + n)));
		} else if (Parcelas.libre(p)) {
			campos = List.of(campo("nombre", "Nombre del nuevo dueño"));
			botones.add(principal(boton("name_tag", "Asignar", "&7Sin coste para el jugador", ANCHO, orden("admin parcela " + p.id() + " asignar =$(nombre)"))));
		}
		botones.add(boton("ender_pearl", "Ir a la parcela", "&7Solo desde la ciudad", ANCHO, orden("/parcela ver " + p.id())));
		if (t != null) {
			botones.add(boton("tnt", "&cLiberar", "&7Elimina todas las construcciones", ANCHO, orden("/parcela admin liberar " + p.id())));
		}
		ventana(j, "Parcela " + p.id(), cuerpo, campos, botones, "/admin parcelas", 2);
	}

	private static void asignarDesdeMenu(ServerPlayer j, Plano.Parcela p, String nombre) {
		UUID id = Parcelas.buscar(nombre);
		String pega = id == null ? Parcelas.ausente(nombre) : pega(id, p);
		if (pega != null) {
			parcela(j, p, "&c" + pega);
			return;
		}
		asignar(j.createCommandSourceStack(), p, nombre);
		Administradores.apuntar(j, "/parcela admin asignar " + p.id() + " " + Parcelas.nombre(id));
		parcela(j, p, "&aParcela asignada.");
	}

	private static void destrozos(ServerPlayer j, String aviso) {
		ventana(
			j, "Destrozos", con(aviso, "&fActúa a 20 bloques a tu alrededor. Ve antes al lugar del destrozo."), List.of(campo("nombre", "Nombre del jugador")),
			varios(
				List.of(principal(boton("written_book", "Ver sus cambios", "&7Las últimas 24 horas, en el chat", ANCHO, orden("admin destrozos buscar =$(nombre)")))),
				Ventanas.grupo("Quién ha sido", List.of(
					boton("spyglass", "Inspeccionar bloques", "&7Haz clic en uno: verás quién lo cambió", ANCHO, orden("/ledger inspect on")),
					boton("structure_void", "Dejar de inspeccionar", "&7Los clics vuelven a ser normales", ANCHO, orden("/ledger inspect off"))
				)),
				Ventanas.grupo("Cómo quedaría", List.of(
					boton("clock", "Sin su última hora", "&7Vista previa, sin sus cambios de la última hora", ANCHO, orden("admin destrozos hora =$(nombre)")),
					boton("clock", "Sin su último día", "&7Vista previa, sin sus cambios de las últimas 24 horas", ANCHO, orden("admin destrozos dia =$(nombre)"))
				)),
				Ventanas.grupo("Después de verlo", List.of(
					boton("lime_dye", "Aplicar", "&7Deshace los cambios de verdad", ANCHO, orden("/ledger preview apply")),
					boton("gray_dye", "Descartar", "&7Cancela la vista previa", ANCHO, orden("/ledger preview cancel"))
				))
			), "/admin", 2
		);
	}

	private static void servidor(ServerPlayer j, String aviso) {
		List<ActionButton> botones = new ArrayList<>();
		botones.add(principal(boton("bell", "Anunciar", "&7Visible para todos los jugadores", ANCHO, orden("admin anunciar =$(mensaje)"))));
		List<ActionButton> mirar = new ArrayList<>(List.of(boton("comparator", "Estado", "&7Rendimiento, memoria y copias", ANCHO, orden("/admin estado"))));
		if (MUSICA) {
			mirar.add(boton("music_disc_cat", "Canciones", "&7Las que suben los jugadores", ANCHO, orden("/admin musica")));
		}
		if (Administradores.principal(j)) {
			mirar.add(boton("chest", "Guardar el mundo", "&7No es una copia de seguridad", ANCHO, orden("/save-all flush")));
		}
		botones.addAll(Ventanas.grupo("Mantenimiento", mirar));
		botones.addAll(Ventanas.grupo("Para todos", List.of(
			boton("clock", "Hora y tiempo", "&7Día, noche, lluvia o despejado", ANCHO, orden("/admin tiempo")),
			Marcador.apagado() ? boton("firework_rocket", "Activar los Juegos", "&7Vuelven las votaciones y las partidas", ANCHO, orden("/juegos activar"))
				: boton("firework_rocket", "Desactivar los Juegos", "&7Termina la partida y no hay más votaciones", ANCHO, orden("/juegos desactivar")),
			Administradores.cerrado() ? boton("oak_door", "Abrir el servidor", "&7Todos pueden volver a entrar", ANCHO, orden("/admin entrada abrir"))
				: boton("iron_door", "&cCerrar el servidor", "&7Solo entran administradores", ANCHO, orden("/admin entrada cerrar"))
		)));
		ventana(j, "Servidor", aviso == null ? List.of() : cuerpo(aviso), List.of(campo("mensaje", "Mensaje para todos", 200)), botones, "/admin", 2);
	}

	private static void modo(ServerPlayer j) {
		boolean obra = Obra.activa(j), creativo = j.isCreative() && !obra, construye = Construir.activo(j);
		List<ActionButton> botones = new ArrayList<>();
		List<ActionButton> modos = new ArrayList<>();
		// Los dos modos en los que no está; el creativo de parcela no cuenta, porque acaba al salir de ella.
		if (!creativo) {
			modos.add(boton("grass_block", "Creativo", "&7En todo el servidor", ANCHO, orden("/gamemode creative")));
		}
		if (!j.isSpectator()) {
			modos.add(boton("ender_eye", "Espectador", "&7Vuela y atraviesa paredes", ANCHO, orden("/gamemode spectator")));
		}
		if (creativo || j.isSpectator()) {
			modos.add(boton("iron_sword", "Supervivencia", "&7El modo normal", ANCHO, orden("/gamemode survival")));
		}
		botones.add(construye ? boton("shield", "Dejar de construir", "&7Vuelve a proteger la ciudad", ANCHO, orden("/construir"))
			: boton("bricks", "Construir libremente", "&7En cualquier lugar, también en la ciudad", ANCHO, orden("/construir")));
		botones.addAll(Ventanas.grupo("Cambiar de modo", modos));
		botones.addAll(Ventanas.grupo("Visibilidad", List.of(
			boton("glass", "Hacerme invisible", "&7Los demás no te ven hasta que salgas", ANCHO, orden("/vanish on")),
			boton("player_head", "Hacerme visible", "&7Los demás vuelven a verte", ANCHO, orden("/vanish off"))
		)));
		ventana(
			j, "Mi modo", cuerpo(null, cifras(
				new Cifra("Modo de juego", j.isSpectator() ? "Espectador" : creativo ? "Creativo" : obra ? "Creativo de parcela" : "Supervivencia"), new Cifra("Construir libremente", construye ? "Activado" : "Desactivado")
			)), List.of(), botones, "/admin", 2
		);
	}

	private static void estado(ServerPlayer j) {
		MinecraftServer s = CalvosCraft.servidor();
		double ms = s.getAverageTickTimeNanos() / 1e6, ticks = Math.min(20, 1000 / Math.max(ms, 1));
		Runtime r = Runtime.getRuntime();
		Duration encendido = Duration.ofMillis(ManagementFactory.getRuntimeMXBean().getUptime());
		LocalDateTime copia = Copias.ultima();
		int zonas = 0;
		for (ServerLevel n : s.getAllLevels()) {
			zonas += n.getChunkSource().getLoadedChunksCount();
		}
		String copiada = copia == null ? "Ninguna" : Administradores.hace(copia.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
		ventana(
			j, "Estado del servidor", cuerpo(
				ticks < 15 ? "&cEl servidor va muy lento y los jugadores notan tirones." : null,
				cifras(
					new Cifra("Rendimiento", ticks >= 19.5 ? "Normal" : ticks >= 15 ? "Algo lento" : "Muy lento"), new Cifra("Ciclos por segundo, de 20", decimal(ticks)),
					new Cifra("Memoria en uso", decimal((r.totalMemory() - r.freeMemory()) / 1073741824.0) + " de " + decimal(r.maxMemory() / 1073741824.0) + " GB")
				),
				cifras(
					new Cifra("Zonas del mundo cargadas", Texto.numero(zonas)), new Cifra("Tiempo encendido", (encendido.toDays() > 0 ? encendido.toDays() + " d " : "") + encendido.toHoursPart() + " h " + encendido.toMinutesPart() + " min"),
					new Cifra("Última copia periódica", mayuscula(copiada))
				)
			), List.of(), List.of(boton("Actualizar", null, ANCHO, orden("/admin estado"))), "/admin servidor", 1
		);
	}

	static String decimal(double n) {
		return String.format(Locale.ROOT, "%.1f", n).replace('.', ',');
	}

	private static void tiempo(ServerPlayer j) {
		ventana(
			j, "Hora y tiempo", "&fEl cambio afecta a todos los jugadores. Después, el tiempo avanza con normalidad.", List.of(),
			List.of(
				boton("sunflower", "Hacer de día", null, ANCHO, orden("/time set day")), boton("red_bed", "Hacer de noche", null, ANCHO, orden("/time set night")),
				boton("feather", "Despejar el cielo", null, ANCHO, orden("/weather clear")), boton("water_bucket", "Hacer que llueva", null, ANCHO, orden("/weather rain")),
				boton("trident", "Provocar una tormenta", null, ANCHO, orden("/weather thunder"))
			), "/admin servidor", 2
		);
	}

	private static void entrada(ServerPlayer j, boolean cerrar, boolean seguro) {
		if (cerrar && !seguro) {
			confirmar(
				j, "¿Cerrar el servidor?", "&fSolo podrán entrar los administradores. Los jugadores conectados pueden continuar.\n&7Puedes volver a permitir el acceso desde aquí o al reiniciar el servidor.",
				"No, dejarlo abierto", "&cSí, cerrarlo", "/admin entrada cerrar confirmar", "/admin servidor"
			);
			return;
		}
		Administradores.cerrar(cerrar);
		Administradores.apuntar(j, cerrar ? "Ha cerrado el servidor" : "Ha abierto el servidor");
		servidor(j, cerrar ? "&aServidor cerrado: solo entran administradores." : "&aServidor abierto: todos pueden entrar.");
	}

	// ---- Monedas en conjunto ----

	private static void economia(ServerPlayer j, String aviso) {
		var semana = Parcelas.semana(0);
		int creadas = semana.values().stream().filter(n -> n > 0).mapToInt(n -> n).sum(), gastadas = -semana.values().stream().filter(n -> n < 0).mapToInt(n -> n).sum();
		ventana(
			j, "Monedas", cuerpo(aviso, cifras(
				new Cifra("Creadas esta semana", Texto.numero(creadas)), new Cifra("Gastadas esta semana", Texto.numero(gastadas)), new Cifra("Diferencia", (creadas < gastadas ? "−" : creadas > gastadas ? "+" : "") + Texto.numero(Math.abs(creadas - gastadas)))
			), texto("&fPara cambiar el saldo de un solo jugador, abre su ficha.")),
			List.of(campo("cuantas", "Monedas para cada conectado", 5)),
			List.of(
				principal(boton("calvoscraft:premio_monedas", "Regalar", "&7La misma cantidad a cada conectado", ANCHO, orden("admin regalar =$(cuantas)"))),
				boton("name_tag", "Un solo jugador", "&7Elige su ficha", ANCHO, orden("/admin jugadores")),
				boton("written_book", "Esta semana", "&7El detalle, en el chat", ANCHO, orden("/monedas semana")),
				boton("book", "La semana pasada", "&7El detalle, en el chat", ANCHO, orden("/monedas semana 1"))
			), "/admin", 2
		);
	}

	private static void regalar(ServerPlayer j, String cuantas, boolean seguro) {
		int n = entero(cuantas);
		List<ServerPlayer> todos = CalvosCraft.servidor().getPlayerList().getPlayers().stream().filter(Sesion::iniciada).toList();
		if (n < 1 || n > REGALO) {
			economia(j, "&cEscribe una cantidad entera, del 1 al " + Texto.numero(REGALO) + ".");
			return;
		}
		if (!seguro) {
			confirmar(
				j, "¿Regalar ¤" + n + "?", "&fCada conectado recibirá &e¤" + n + "&f. Ahora hay &e" + todos.size() + "&f, así que se crearán &e" + (long) n * todos.size() + "&f.",
				"No, cancelar", "Sí, regalarlas", "/admin regalar confirmar " + n, "/admin economia"
			);
			return;
		}
		Parcelas.repartir(todos.stream().collect(Collectors.toMap(ServerPlayer::getUUID, o -> n)), "Entregadas por administradores");
		for (ServerPlayer o : todos) {
			Mercado.asentar(o);
			o.sendSystemMessage(Texto.aviso("&aEl servidor te regala &e¤" + n));
		}
		Administradores.apuntar(j, "Ha regalado " + n + " monedas a cada uno de los " + todos.size() + " conectados");
		economia(j, "&aRegalo entregado a " + todos.size() + (todos.size() == 1 ? " jugador." : " jugadores."));
	}

	// ---- Cuentas ----

	private static void plaza(ServerPlayer j, UUID id) {
		ServerPlayer otro = conectado(id);
		if (otro == null || !Sesion.iniciada(otro)) {
			ficha(j, id, "&cAhora no está conectado.");
		} else if (Juegos.juega(otro)) {
			ficha(j, id, "&cEstá jugando a los Juegos del Calvo.");
		} else {
			otro.stopRiding();
			Bienvenida.alSpawn(otro);
			otro.sendSystemMessage(Texto.aviso("&fUn administrador te ha enviado a la plaza."));
			Administradores.apuntar(j, "Ha enviado a " + Parcelas.nombre(id) + " a la plaza");
			ficha(j, id, "&aYa está en la plaza.");
		}
	}

	/** Con la contraseña de un administrador se tendrían sus permisos: solo la cambia un principal, y la de un fijo, solo él mismo. */
	private static boolean puedeClave(ServerPlayer j, UUID id) {
		return !id.equals(j.getUUID()) && (!Administradores.esAdmin(id) || Administradores.principal(j) && !(Administradores.esPrincipal(id) && Administradores.fijo(id)))
			&& Sesion.conClave(Parcelas.nombre(id));
	}

	private static void clave(ServerPlayer j, UUID id, boolean seguro) {
		String n = Parcelas.nombre(id);
		if (!puedeClave(j, id)) {
			ficha(j, id, "&cNo puedes cambiar la contraseña de esta cuenta, o no entra con contraseña.");
			return;
		}
		if (!seguro) {
			confirmar(
				j, "¿Cambiar la contraseña de " + n + "?", "&fLa actual dejará de funcionar y verás una provisional para dársela.\n&eComprueba antes que quien te la pide es de verdad " + n + ".",
				"No, cancelar", "Sí, cambiarla", "/admin clave " + n + " confirmar", "/admin jugador " + n
			);
			return;
		}
		StringBuilder nueva = new StringBuilder();
		for (int i = 0; i < 10; i++) {
			nueva.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
		}
		Administradores.consola("auth update " + n + " " + nueva);
		Administradores.apuntar(j, "Ha cambiado la contraseña de " + n);
		ventana(
			j, "Contraseña de " + n, List.of(
				cifras(new Cifra("Contraseña provisional", nueva.toString())),
				texto("&fDásela en privado y pídele que la cambie al entrar con &e/contraseña&f.\n&7No se volverá a mostrar.")
			), List.of(), List.of(deJugador(n, "Volver a su ficha", null, 220, orden("/admin jugador " + n))), "/admin jugadores", 1
		);
	}

	private static void bloqueados(ServerPlayer j, String aviso) {
		List<UserBanListEntry> todos = CalvosCraft.servidor().getPlayerList().getBans().getEntries().stream().filter(e -> e.getUser() != null)
			.sorted(Comparator.comparing(UserBanListEntry::getCreated).reversed()).limit(2 * POR_PAGINA).toList();
		List<ActionButton> botones = new ArrayList<>();
		for (UserBanListEntry e : todos) {
			String hasta = e.getExpires() == null ? "Sin límite" : "Hasta el " + e.getExpires().toInstant().atZone(ZoneId.of("Europe/Madrid")).format(FECHA);
			botones.add(deJugador(e.getUser().name(), e.getUser().name(), "&f" + hasta + "\n&7" + (e.getReason() == null ? "Sin motivo" : e.getReason().replace("&", "")) + "\nPor " + e.getSource(), ANCHO, orden("/admin desbloquear " + e.getUser().name())));
		}
		if (botones.isEmpty()) {
			jugadores(j, con(aviso, "&fNo hay ningún jugador bloqueado."));
			return;
		}
		ventana(j, "Jugadores bloqueados", con(aviso, "&fPulsa un nombre para retirar el bloqueo."), List.of(), botones, "/admin jugadores", 2);
	}

	private static void desbloquear(ServerPlayer j, String nombre, boolean seguro) {
		UserBanList lista = CalvosCraft.servidor().getPlayerList().getBans();
		UserBanListEntry e = lista.getEntries().stream().filter(b -> b.getUser() != null && b.getUser().name().equalsIgnoreCase(nombre)).findFirst().orElse(null);
		if (e == null) {
			bloqueados(j, "&c" + nombre + " no está bloqueado.");
		} else if (!seguro) {
			confirmar(
				j, "¿Dejar entrar a " + e.getUser().name() + "?", "&fMotivo del bloqueo: &e" + (e.getReason() == null ? "sin motivo" : e.getReason().replace("&", "")), "No, sigue bloqueado", "Sí, retirar el bloqueo",
				"/admin desbloquear " + e.getUser().name() + " confirmar", "/admin bloqueados"
			);
		} else {
			lista.remove(e.getUser());
			Administradores.apuntar(j, "Ha retirado el bloqueo de " + e.getUser().name());
			bloqueados(j, "&aBloqueo retirado: " + e.getUser().name() + " ya puede entrar.");
		}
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
			botones.add(boton(GUIA.get(i)[2], GUIA.get(i)[0], null, ANCHO, orden("/admin guia " + (i + 1))));
		}
		ventana(j, "Guía de administración", "&fAbre el menú con &e/admin &fo desde &e/ayuda&f. Solo está disponible para los administradores.", List.of(), botones, "/admin", 2);
	}

	private static void apartado(ServerPlayer j, int n) {
		String[] a = GUIA.get(n - 1);
		ventana(
			j, a[0], a[1], List.of(), List.of(n < GUIA.size() ? boton(GUIA.get(n)[2], GUIA.get(n)[0], "&7Apartado siguiente", 220, orden("/admin guia " + (n + 1))) : boton("command_block", "Abrir el menú", null, 220, orden("/admin"))),
			"/admin guia", 1
		);
	}
}
