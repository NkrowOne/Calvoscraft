package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.CommandNode;
import gg.calvos.craft.CalvosCraft;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/**
 * Nombres claros, en español, para los comandos de Minecraft y de otros mods. Los de siempre siguen valiendo, pero no salen en la lista.
 * Se registra cuando ya están los de todos los mods.
 */
public final class Nombres {
	/** De quién es cada nombre nuevo, para las reglas de combate y de viajes. */
	private static final Map<String, String> ORIGINALES = Map.of(
		"casa", "home", "casa guardar", "sethome", "casa borrar", "delhome", "casa lista", "homes", "casa renombrar", "renombrar",
		"ir", "tpa", "traer", "tpahere", "aceptar", "tpaccept", "rechazar", "tpdeny"
	);
	/** Los botones que otros mods ponen en el chat, con el nombre que conoce el juego de cada jugador: si no, pide confirmación. */
	private static final List<Map.Entry<String, String>> BOTONES = List.of(
		Map.entry("/tpaccept", "/aceptar"), Map.entry("/tpdeny", "/rechazar"), Map.entry("/sethome", "/casa guardar"), Map.entry("/home", "/casa"),
		Map.entry("/mail read", "/correo leer"), Map.entry("/mail send", "/correo enviar"), Map.entry("/mail delete", "/correo borrar")
	);

	private Nombres() {
	}

	/** @return el comando al que equivale: «casa guardar» es «sethome» */
	public static String original(String raiz, String parte) {
		return ORIGINALES.getOrDefault(raiz + " " + parte, ORIGINALES.getOrDefault(raiz, raiz));
	}

	/** Lo que ejecuta un botón de Solstice, con el nombre nuevo. */
	public static String boton(String orden) {
		for (var b : BOTONES) {
			if (orden.startsWith(b.getKey() + " ")) {
				String resto = orden.substring(b.getKey().length());
				if (b.getKey().equals("/mail delete") && resto.matches(" \\d+1")) {
					// Solstice cuenta desde cero y pega un 1 detrás, en vez de sumarlo: el correo 1 sale como «01».
					resto = " " + (Integer.parseInt(resto.substring(1, resto.length() - 1)) + 1);
				}
				return b.getValue() + resto;
			}
		}
		return orden;
	}

	/** Los rellena Solstice al arrancar: si el primero ha ignorado al segundo; el otro, para quien no está conectado. */
	public static BiPredicate<ServerPlayer, ServerPlayer> ignorados = (quien, autor) -> false;
	public static BiPredicate<UUID, UUID> ignoradosDe = (quien, autor) -> false;

	public static boolean ignora(ServerPlayer quien, ServerPlayer autor) {
		return autor != null && ignorados.test(quien, autor);
	}

	static boolean ignora(UUID quien, ServerPlayer autor) {
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
		return j != null ? ignora(j, autor) : ignoradosDe.test(quien, autor.getUUID());
	}

	/** Ninguno de los dos tiene por qué estar conectado. */
	static boolean ignora(UUID quien, UUID autor) {
		ServerPlayer a = CalvosCraft.servidor().getPlayerList().getPlayer(autor);
		return a != null ? ignora(quien, a) : ignoradosDe.test(quien, autor);
	}

	public static Optional<GameProfile> perfil(String nombre) {
		return perfil(Parcelas.buscar(nombre));
	}

	public static Optional<GameProfile> perfil(UUID id) {
		return Parcelas.perfil(id);
	}

	public static void registrar(CommandDispatcher<CommandSourceStack> d) {
		atajo(d, literal("ir").executes(c -> Comandos.con(c, (j, x) -> Ventanas.reunirse(j))), "tpa");
		atajo(d, literal("traer").executes(c -> Comandos.con(c, (j, x) -> Ventanas.reunirse(j))), "tpahere");
		atajo(d, literal("aceptar"), "tpaccept");
		atajo(d, literal("rechazar"), "tpdeny");
		atajo(d, literal("mensaje").executes(c -> ejemplo(c, "/mensaje", "el nombre y tu mensaje", "/mensaje Ana ¿Construimos?")), "msg");
		atajo(d, literal("responder").executes(c -> ejemplo(c, "/responder", "tu mensaje. Se enviará a la última persona que te haya escrito", "/responder Voy")), "r");
		atajo(d, literal("ignorar").executes(c -> ejemplo(c, "/ignorar", "un nombre para ocultar sus mensajes. Repítelo para volver a verlos", "/ignorar Ana")), "ignore");
		atajo(d, literal("sentarse"), "sit");

		CommandNode<CommandSourceStack> casa = nodo(d, "home");
		if (casa != null) {
			var nueva = literal("casa").requires(casa.getRequirement()).executes(c -> casa(c, d, false));
			nueva.then(atajo(literal("guardar").executes(c -> hacer(c, "sethome casa")), nodo(d, "sethome")));
			nueva.then(atajo(literal("borrar").executes(c -> hacer(c, "delhome casa")), nodo(d, "delhome")));
			nueva.then(
				literal("renombrar").then(
					argument("casa", StringArgumentType.word()).suggests(Casas::sugerir)
						.then(argument("nombre", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> Casas.renombrar(j, StringArgumentType.getString(x, "casa"), StringArgumentType.getString(x, "nombre")))))
				)
			);
			nueva.then(literal("lista").executes(c -> casa(c, d, true)));
			casa.getChildren().forEach(nueva::then); // El nombre de la casa, con sus sugerencias.
			d.register(nueva);
		}
		CommandNode<CommandSourceStack> correo = nodo(d, "mail");
		if (correo != null) {
			var nuevo = literal("correo").requires(correo.getRequirement()).executes(correo.getCommand());
			nuevo.then(atajo(literal("enviar"), correo.getChild("send")));
			nuevo.then(atajo(literal("leer"), correo.getChild("read")));
			nuevo.then(atajo(literal("borrar"), correo.getChild("delete")));
			d.register(nuevo);
		}
		d.register(
			literal("skin").executes(c -> Comandos.con(c, (j, x) -> Ventanas.skin(j)))
				.then(literal("quitar").executes(c -> hacer(c, "skin clear")))
				.then(argument("nombre", StringArgumentType.word()).executes(c -> hacer(c, "skin set mojang " + StringArgumentType.getString(c, "nombre"))))
		);
		d.register(literal("contraseña").executes(c -> Comandos.con(c, (j, x) -> {
			if (Cuentas.sinContrasena(j)) {
				j.sendSystemMessage(Texto.aviso("&fEntras con tu cuenta de Bedrock: no necesitas contraseña."));
			} else {
				Ventanas.contrasena(j, null);
			}
		})));
		d.register(
			literal("recetas").executes(c -> Comandos.con(c, (j, x) -> Recetas.abrir(j)))
				.then(literal("todas").executes(c -> Comandos.con(c, (j, x) -> Recetas.todas(j))))
				.then(literal("tema").then(argument("cual", StringArgumentType.word()).executes(c -> Comandos.con(c, (j, x) -> Recetas.tema(j, StringArgumentType.getString(x, "cual"))))))
				.then(argument("objeto", StringArgumentType.greedyString()).executes(c -> Comandos.con(c, (j, x) -> Recetas.escrito(j, StringArgumentType.getString(x, "objeto")))))
		);
		d.register(
			literal("muebles").executes(c -> Comandos.con(c, (j, x) -> MenuMuebles.abrir(j, "")))
				.then(argument("nombre", StringArgumentType.greedyString()).executes(c -> Comandos.con(c, (j, x) -> MenuMuebles.abrir(j, StringArgumentType.getString(x, "nombre")))))
		);
		d.register(
			literal("pagar").executes(c -> Comandos.con(c, (j, x) -> MenuEnvios.pagar(j, null)))
				.then(
					argument("jugador", StringArgumentType.word()).suggests(Comandos.NOMBRES)
						.executes(c -> Comandos.con(c, (j, x) -> MenuEnvios.pagar(j, StringArgumentType.getString(x, "jugador"))))
						.then(argument("cuantas", IntegerArgumentType.integer(1, 1_000_000)).executes(c -> Comandos.con(c, Comandos::enviar)))
				)
		);
		d.register(literal("clasificacion").executes(c -> Comandos.con(c, (j, x) -> Ventanas.calvas(j))));
	}

	/** A la casa que tenga, sin que haga falta recordar cómo la llamó, o a la lista de todas. */
	private static int casa(CommandContext<CommandSourceStack> c, CommandDispatcher<CommandSourceStack> d, boolean lista) throws CommandSyntaxException {
		return Comandos.con(c, (j, x) -> {
			Consumer<Runnable> luego = Camino.luego(j);
			d.getCompletionSuggestions(d.parse("home ", x.getSource())).thenAccept(s -> {
				List<String> tiene = s.getList().stream().map(Suggestion::getText).toList();
				if (tiene.isEmpty()) {
					j.sendSystemMessage(
						Texto.aviso("&fAún no has guardado ninguna casa. ").append(Texto.boton("&a[Establecer mi ubicación como casa]", "/casa guardar", "&7En tu parcela o fuera de la ciudad"))
					);
				} else {
					luego.accept(() -> hacer(j, lista ? "homes" : tiene.contains("casa") ? "home casa" : tiene.size() == 1 ? "home " + tiene.getFirst() : "homes"));
				}
			});
		});
	}

	private static CommandNode<CommandSourceStack> nodo(CommandDispatcher<CommandSourceStack> d, String nombre) {
		CommandNode<CommandSourceStack> n = d.getRoot().getChild(nombre);
		if (n == null) {
			CalvosCraft.LOG.warn("Falta el comando /{}: su nombre nuevo no estará disponible", nombre);
			return null;
		}
		return n.getRedirect() != null && n.getChildren().isEmpty() ? n.getRedirect() : n;
	}

	private static void atajo(CommandDispatcher<CommandSourceStack> d, LiteralArgumentBuilder<CommandSourceStack> nuevo, String viejo) {
		CommandNode<CommandSourceStack> n = nodo(d, viejo);
		if (n != null) {
			d.register(atajo(nuevo, n));
		}
	}

	private static LiteralArgumentBuilder<CommandSourceStack> atajo(LiteralArgumentBuilder<CommandSourceStack> nuevo, CommandNode<CommandSourceStack> viejo) {
		if (viejo == null) {
			return nuevo;
		}
		if (nuevo.getCommand() == null) {
			nuevo.executes(viejo.getCommand());
		}
		return nuevo.requires(viejo.getRequirement()).redirect(viejo);
	}

	private static int ejemplo(CommandContext<CommandSourceStack> c, String orden, String que, String muestra) throws CommandSyntaxException {
		return Comandos.con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&fEscribe &e" + orden + (que.startsWith("el nombre y") ? "&f, " : "&f y ") + que + ". &7Por ejemplo: " + muestra)));
	}

	private static int hacer(CommandContext<CommandSourceStack> c, String orden) throws CommandSyntaxException {
		return Comandos.con(c, (j, x) -> hacer(j, orden));
	}

	static void hacer(ServerPlayer j, String orden) {
		j.level().getServer().getCommands().performPrefixedCommand(j.createCommandSourceStack(), orden);
	}
}
