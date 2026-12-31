package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Administracion.con;
import static gg.calvos.craft.juego.Administracion.cuerpo;
import static gg.calvos.craft.juego.Administracion.confirmar;
import static gg.calvos.craft.juego.Administracion.orden;
import static gg.calvos.craft.juego.Administracion.ventana;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.campo;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.deJugador;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.juego.Ventanas.Cifra;
import gg.calvos.craft.mixin.CommandNodeAccessor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Quién es administrador y qué ha hecho cada uno.
 *
 * <p>Hay dos rangos: el administrador usa todo el panel, y el principal, además, nombra y retira a los demás.
 * Los de la variable ADMINS del servidor son siempre principales: nadie puede retirarlos ni impedirles entrar desde el juego.
 */
public final class Administradores {
	/** Solo para los principales, los registre quien los registre: con ellos se cambian los permisos y las cuentas. */
	private static final Set<String> RESERVADOS = Set.of("op", "deop", "auth", "lp", "luckperms");
	/** Los que van contra un jugador: un administrador no puede usarlos con un principal. */
	private static final Set<String> SANCIONES = Set.of("kick", "ban", "ban-ip", "tempban", "mute", "jail");
	/** Lo que se apunta en el registro; nunca los mensajes ni las contraseñas. */
	private static final Set<String> APUNTADOS = Set.of(
		"op", "deop", "kick", "ban", "ban-ip", "tempban", "pardon", "pardon-ip", "unban", "mute", "unmute", "jail", "unjail", "whitelist",
		"gamemode", "give", "clear", "kill", "tp", "teleport", "tphere", "tpoffline", "invsee", "enderchest", "heal", "god", "fly", "vanish",
		"execute", "sudo", "doas", "fill", "clone", "setblock", "summon", "data", "gamerule", "difficulty", "time", "weather",
		"ledger", "broadcast", "stop", "restart", "reiniciar", "save-all", "construir", "ampliacion", "auth", "lp", "luckperms"
	);
	/** De nuestros comandos, solo las partes de administrador. */
	private static final Map<String, Set<String>> PARTES = Map.of(
		"monedas", Set.of("dar", "quitar", "fijar"), "parcela", Set.of("admin"), "misiones", Set.of("poner"), "juegos", Set.of("activar", "desactivar", "terminar"), "concurso", Set.of("descartar"), "caza", Set.of("empezar", "terminar")
	);
	private static final int GUARDADOS = 500;
	private static final int POR_PAGINA = 12;
	private static final int LARGO = 100;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Set<String> FIJOS = Stream.of(Optional.ofNullable(System.getenv("ADMINS")).orElse("").split("[,\\s]+"))
		.filter(n -> !n.isEmpty()).map(n -> n.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());

	private record Apunte(long cuando, String quien, String que) {
	}

	private static final class Datos {
		final List<Apunte> registro = new ArrayList<>();
		/** Retirados mientras no estaban conectados: al volver, dejan el modo creativo o de espectador. */
		final Set<UUID> retirados = new HashSet<>();
	}

	private static Datos datos = new Datos();
	private static Path archivo;
	/** Solo pueden entrar los administradores. No se guarda: al reiniciar, el servidor vuelve a estar abierto. */
	private static boolean cerrado;

	private Administradores() {
	}

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/administracion.json");
		cerrado = false;
		datos = new Datos();
		try {
			if (Files.exists(archivo)) {
				Datos d = GSON.fromJson(Files.readString(archivo), Datos.class);
				if (d != null && d.registro != null && d.retirados != null) {
					datos = d;
				}
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.error("No se ha podido leer el registro de administración: se empieza uno nuevo", e);
		}
	}

	private static void guardar() {
		try {
			Archivos.escribir(archivo, GSON.toJson(datos));
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se ha podido guardar el registro de administración", e);
		}
	}

	// ---- Rangos ----

	static boolean principal(CommandSourceStack quien) {
		return quien.permissions().hasPermission(Permissions.COMMANDS_OWNER);
	}

	static boolean principal(ServerPlayer j) {
		return j.permissions().hasPermission(Permissions.COMMANDS_OWNER);
	}

	private static NameAndId ficha(UUID id) {
		return new NameAndId(id, Parcelas.nombre(id));
	}

	/** El rango guardado, esté o no conectado. */
	private static PermissionLevel nivel(NameAndId quien) {
		ServerOpListEntry e = CalvosCraft.servidor().getPlayerList().getOps().get(quien);
		return e == null ? PermissionLevel.ALL : e.permissions().level();
	}

	public static boolean esPrincipal(NameAndId quien) {
		return nivel(quien).isEqualOrHigherThan(PermissionLevel.OWNERS);
	}

	static boolean esPrincipal(UUID id) {
		return esPrincipal(ficha(id));
	}

	static boolean esAdmin(UUID id) {
		return nivel(ficha(id)).isEqualOrHigherThan(PermissionLevel.GAMEMASTERS);
	}

	private static boolean fijo(String nombre) {
		return FIJOS.contains(nombre.toLowerCase(Locale.ROOT));
	}

	static boolean fijo(UUID id) {
		return fijo(Parcelas.nombre(id));
	}

	/** Los comandos con los que se cambian permisos y cuentas quedan para los principales y la consola. Va después de los de todos los mods. */
	public static void reservar(CommandDispatcher<CommandSourceStack> d) {
		for (String nombre : RESERVADOS) {
			CommandNode<CommandSourceStack> n = d.getRoot().getChild(nombre);
			if (n != null) {
				Predicate<CommandSourceStack> antes = n.getRequirement();
				((CommandNodeAccessor) (Object) n).calvoscraft$requisito((Predicate<CommandSourceStack>) q -> principal(q) && antes.test(q));
			}
		}
	}

	/** Lo que se aplica a cualquier comando de un administrador antes de ejecutarlo. @return si se ha impedido */
	public static boolean revisar(ServerPlayer j, CommandSourceStack quien, String raiz, String parte, String texto) {
		if (!Administracion.puede(j)) {
			return false;
		}
		String[] trozos = texto.strip().split("\\s+");
		// Así lo pide el mapa de Xaero, también el de un modpack antiguo. «/tp X Y Z» y «/tp Nombre», escritos en el chat, siguen valiendo.
		if ((raiz.equals("tp") || raiz.equals("teleport")) && trozos.length > 1 && trozos[1].equals("@s")) {
			j.sendSystemMessage(Texto.aviso("&cEl mapa no permite teletransportarse. &fElige «Guíame hasta allí» para llegar a pie."));
			return true;
		}
		UUID contra = trozos.length > 1 ? Parcelas.buscar(trozos[1]) : null;
		if (contra == null && trozos.length > 1) {
			contra = Parcelas.deBedrock(trozos[1]);
		}
		if (contra != null) {
			if (SANCIONES.contains(raiz) && esPrincipal(contra) && (!principal(quien) || fijo(contra))) {
				j.sendSystemMessage(Texto.aviso("&cNo puedes sancionar a " + Parcelas.nombre(contra) + ": es administrador principal."));
				return true;
			}
			if (raiz.equals("deop") && principal(quien)) {
				String pega = pega(j, contra);
				if (pega != null) {
					j.sendSystemMessage(Texto.aviso("&c" + pega));
					return true;
				}
			}
		}
		if (APUNTADOS.contains(raiz) || PARTES.getOrDefault(raiz, Set.of()).contains(parte)) {
			// Detrás de «auth» puede ir una contraseña.
			apuntar(j, "/" + (raiz.equals("auth") ? String.join(" ", List.of(trozos).subList(0, Math.min(2, trozos.length))) : String.join(" ", trozos)));
		}
		return false;
	}

	// ---- Entrada ----

	static boolean cerrado() {
		return cerrado;
	}

	static void cerrar(boolean si) {
		cerrado = si;
	}

	/** Lo que lee quien intenta entrar con el servidor cerrado, o null si puede. */
	public static Component impideEntrar(NameAndId quien) {
		return !cerrado || nivel(quien).isEqualOrHigherThan(PermissionLevel.GAMEMASTERS) ? null
			: Texto.de("&6&lCALVOSCRAFT\n\n&fEl servidor está cerrado por mantenimiento.\n&7Inténtalo de nuevo más tarde.");
	}

	// ---- Cambios de rango ----

	/** Por qué no se le puede bajar de rango, o null si se puede. */
	private static String pega(ServerPlayer j, UUID id) {
		if (id.equals(j.getUUID())) {
			return "No puedes cambiar tu propio rango. Debe hacerlo otro administrador principal.";
		}
		return fijo(id) ? Parcelas.nombre(id) + " es administrador principal fijo: figura en la variable ADMINS del servidor." : null;
	}

	private static void cambiar(ServerPlayer j, UUID id, String rango, boolean seguro) {
		String n = Parcelas.nombre(id);
		String pega = pega(j, id);
		if (pega != null) {
			detalle(j, id, "&c" + pega);
			return;
		}
		PermissionLevel antes = nivel(ficha(id)), nuevo = switch (rango) {
			case "principal" -> PermissionLevel.OWNERS;
			case "administrador" -> PermissionLevel.ADMINS;
			default -> PermissionLevel.ALL;
		};
		if (antes == nuevo) {
			detalle(j, id, "&f" + n + " ya tiene ese rango.");
			return;
		}
		if (!seguro) {
			String cuerpo = switch (rango) {
				case "principal" -> "&fPodrá nombrar y retirar a otros administradores, también a ti si no eres fijo, y restablecer contraseñas de administradores.";
				case "administrador" -> "&fPodrá usar todo el panel: monedas, parcelas, sanciones, inventarios y modo creativo. No podrá nombrar a otros administradores.";
				default -> "&fDejará de tener acceso al panel y a los comandos de administrador. Conserva sus monedas y su parcela.";
			};
			if (nuevo != PermissionLevel.ALL && conClave(id)) {
				cuerpo += "\n\n&eEntra con contraseña. &fPídele que use una larga y que no la repita: quien la averigüe tendrá los mismos permisos.";
			}
			confirmar(
				j, rango.equals("ninguno") ? "¿Retirar a " + n + "?" : "¿Nombrar a " + n + " administrador" + (rango.equals("principal") ? " principal?" : "?"), cuerpo,
				"No, cancelar", rango.equals("ninguno") ? "&cSí, retirarlo" : "Sí, nombrarlo", "/admin rango " + n + " " + rango + " confirmar",
				antes == PermissionLevel.ALL ? "/admin administradores" : "/admin administrador " + n
			);
			return;
		}
		poner(id, nuevo);
		String hecho = switch (rango) {
			case "principal" -> "es ahora administrador principal";
			case "administrador" -> "es ahora administrador";
			default -> "ya no es administrador";
		};
		apuntar(j, switch (rango) {
			case "principal" -> "Ha nombrado a " + n + " administrador principal";
			case "administrador" -> "Ha nombrado a " + n + " administrador";
			default -> "Ha retirado a " + n + " como administrador";
		});
		CalvosCraft.LOG.info("{}: {} {}", j.getScoreboardName(), n, hecho);
		if (nuevo == PermissionLevel.ALL) {
			lista(j, "&a" + n + " " + hecho + ".");
		} else {
			detalle(j, id, "&a" + n + " " + hecho + ".");
		}
	}

	private static void poner(UUID id, PermissionLevel nivel) {
		MinecraftServer s = CalvosCraft.servidor();
		NameAndId quien = ficha(id);
		ServerPlayer otro = s.getPlayerList().getPlayer(id);
		if (nivel == PermissionLevel.ALL) {
			s.getPlayerList().deop(quien);
			if (otro == null) {
				datos.retirados.add(id);
				guardar();
			} else {
				normal(otro);
				otro.sendSystemMessage(Texto.aviso("&fYa no eres administrador."));
			}
			return;
		}
		s.getPlayerList().op(quien, Optional.of(LevelBasedPermissionSet.forLevel(nivel)), Optional.empty());
		s.getPlayerList().getBans().remove(quien);
		if (datos.retirados.remove(id)) {
			guardar();
		}
		if (otro != null) {
			otro.sendSystemMessage(Texto.aviso("&aEres administrador" + (nivel == PermissionLevel.OWNERS ? " principal" : "") + ". &fAbre el panel con &e/admin"));
		}
	}

	/** Deja sin efecto lo que solo puede tener un administrador. */
	private static void normal(ServerPlayer j) {
		Construir.apagar(j);
		if (!Juegos.juega(j) && !Obra.activa(j) && (j.isCreative() || j.isSpectator())) {
			consola("gamemode survival " + j.getScoreboardName());
		}
		if (CalvosCraft.servidor().getCommands().getDispatcher().getRoot().getChild("vanish") != null) {
			consola("vanish off " + j.getScoreboardName());
		}
	}

	static void consola(String orden) {
		MinecraftServer s = CalvosCraft.servidor();
		s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), orden);
	}

	public static void entrar(ServerPlayer j) {
		if (datos.retirados.remove(j.getUUID())) {
			guardar();
			if (!Administracion.puede(j)) {
				normal(j);
			}
		}
	}

	private static boolean conClave(UUID id) {
		return Sesion.conClave(Parcelas.nombre(id));
	}

	// ---- Registro ----

	static void apuntar(ServerPlayer j, String que) {
		datos.registro.add(new Apunte(System.currentTimeMillis(), j.getScoreboardName(), que.length() > LARGO ? que.substring(0, LARGO) + "…" : que));
		while (datos.registro.size() > GUARDADOS) {
			datos.registro.removeFirst();
		}
		guardar();
	}

	static String hace(long cuando) {
		Duration d = Duration.between(Instant.ofEpochMilli(cuando), Instant.now());
		return d.toMinutes() < 1 ? "ahora" : d.toHours() < 1 ? "hace " + d.toMinutes() + " min" : d.toDays() < 1 ? "hace " + d.toHours() + " h" : "hace " + d.toDays() + (d.toDays() == 1 ? " día" : " días");
	}

	static void registro(ServerPlayer j, int pagina) {
		List<Apunte> todos = datos.registro.reversed();
		int paginas = Math.max(1, (todos.size() + POR_PAGINA - 1) / POR_PAGINA), esta = Math.min(pagina, paginas);
		List<List<MutableComponent>> filas = todos.stream().skip((esta - 1L) * POR_PAGINA).limit(POR_PAGINA).map(a -> List.of(
			Texto.de("&7" + hace(a.cuando)), Ventanas.jugador(a.quien), Component.literal(a.que).withStyle(a.que.startsWith("/") ? ChatFormatting.AQUA : ChatFormatting.WHITE)
		)).toList();
		List<ActionButton> botones = new ArrayList<>();
		if (esta > 1) {
			botones.add(Ventanas.con(boton("Más recientes", null, 150, orden("/admin registro " + (esta - 1))), "anterior"));
		}
		if (esta < paginas) {
			botones.add(Ventanas.con(boton("Más antiguos", null, 150, orden("/admin registro " + (esta + 1))), "siguiente"));
		}
		if (botones.isEmpty()) {
			botones.add(boton("Actualizar", null, 150, orden("/admin registro")));
		}
		List<DialogBody> cuerpo = new ArrayList<>(List.of(todos.isEmpty() ? texto("&fTodavía no hay nada apuntado.") : Ventanas.tabla("Cuándo:92,Quién:138,Qué ha hecho", filas)));
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&lRegistro de administración"), "seccion=calvoscraft:gorro_corona" + (paginas > 1 ? ";pagina=" + esta + "/" + paginas + ";cuantos=" + todos.size() + " anotaciones" : "")),
			true, DialogAction.CLOSE, cuerpo, List.of(), botones, Ventanas.con(boton("Volver", null, 100, orden("/admin administradores")), "volver"), 2
		);
	}

	// ---- Ventanas ----

	static void lista(ServerPlayer j, String aviso) {
		List<ServerOpListEntry> todos = CalvosCraft.servidor().getPlayerList().getOps().getEntries().stream()
			.sorted(Comparator.comparing((ServerOpListEntry e) -> -e.permissions().level().id()).thenComparing(e -> e.getUser().name(), String.CASE_INSENSITIVE_ORDER)).toList();
		List<ActionButton> botones = new ArrayList<>();
		botones.add(Ventanas.principal(boton("name_tag", "Nombrar administrador", "&7A quien escribas arriba", 150, orden("admin nombrar =$(nombre)"))));
		botones.add(boton("written_book", "Registro", "&7Qué ha hecho cada uno", 150, orden("/admin registro")));
		for (ServerOpListEntry e : todos) {
			NameAndId u = e.getUser();
			boolean esta = CalvosCraft.servidor().getPlayerList().getPlayer(u.id()) != null, manda = e.permissions().level() == PermissionLevel.OWNERS;
			// Quien recibió el permiso desde la consola puede no haber entrado nunca.
			Parcelas.conocer(u.id(), u.name());
			botones.add(deJugador(u.name(), u.name() + (manda ? " &6★" : ""), "&7" + (manda ? "Principal" : "Administrador") + (esta ? " · Conectado" : ""), 150, orden("/admin administrador " + u.name())));
		}
		ventana(
			j, "Administradores", con(aviso, "&fLos principales (&6★&f) nombran y retiran a los demás."),
			List.of(campo("nombre", "Nombre del jugador")), botones, "/admin", 2
		);
	}

	static void nombrar(ServerPlayer j, String nombre) {
		UUID id = Parcelas.buscar(nombre);
		if (id == null) {
			lista(j, nombre.isEmpty() ? "&cEscribe un nombre." : "&c" + Parcelas.ausente(nombre));
		} else if (esAdmin(id)) {
			detalle(j, id, "&f" + Parcelas.nombre(id) + " ya es administrador.");
		} else {
			cambiar(j, id, "administrador", false);
		}
	}

	static void rango(ServerPlayer j, UUID id, String rango, boolean seguro) {
		cambiar(j, id, rango, seguro);
	}

	static void detalle(ServerPlayer j, UUID id, String aviso) {
		String n = Parcelas.nombre(id);
		if (!esAdmin(id)) {
			lista(j, con(aviso, "&f" + n + " no es administrador."));
			return;
		}
		boolean manda = esPrincipal(id), yo = id.equals(j.getUUID());
		String ultimo = datos.registro.reversed().stream().filter(a -> a.quien.equalsIgnoreCase(n)).findFirst().map(a -> hace(a.cuando)).orElse("ninguna");
		List<ActionButton> botones = new ArrayList<>();
		if (!yo && !fijo(id)) {
			botones.add(
				manda ? boton("iron_ingot", "Dejar como administrador", "&7Ya no podrá nombrar a otros", 220, orden("/admin rango " + n + " administrador"))
					: boton("calvoscraft:gorro_corona", "Hacer principal", "&7Podrá nombrar y retirar a otros", 220, orden("/admin rango " + n + " principal"))
			);
			botones.add(boton("barrier", "&cRetirar permisos", "&7Vuelve a ser un jugador", 220, orden("/admin rango " + n + " ninguno")));
		}
		botones.add(deJugador(n, "Ficha del jugador", "&7Monedas, parcelas e inventario", 220, orden("/admin jugador " + n)));
		List<DialogBody> cuerpo = cuerpo(aviso, cifras(new Cifra("Rango", manda ? "Principal" : "Administrador"), new Cifra("Última acción", ultimo.substring(0, 1).toUpperCase(Locale.ROOT) + ultimo.substring(1))));
		if (yo && (aviso == null || !aviso.startsWith("&c"))) {
			cuerpo.add(texto("&7Tu rango solo puede cambiarlo otro administrador principal."));
		} else if (fijo(id) && (aviso == null || !aviso.startsWith("&c"))) {
			cuerpo.add(texto("&7Es fijo: figura en la variable ADMINS del servidor y no se puede retirar desde el juego."));
		}
		ventana(j, n, cuerpo, List.of(), botones, "/admin administradores", 1);
	}
}
