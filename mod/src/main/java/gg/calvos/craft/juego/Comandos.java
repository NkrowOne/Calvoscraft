package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.ciudad.Plano;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

public final class Comandos {
	private static final SuggestionProvider<CommandSourceStack> NOMBRES = (c, b) -> SharedSuggestionProvider.suggest(Parcelas.nombres(), b);

	@FunctionalInterface
	private interface Accion {
		void hacer(ServerPlayer j, CommandContext<CommandSourceStack> c);
	}

	private Comandos() {
	}

	private static int con(CommandContext<CommandSourceStack> c, Accion a) throws CommandSyntaxException {
		ServerPlayer j = c.getSource().getPlayerOrException();
		if (j.level().dimension() == CalvosCraft.LIMBO) {
			return 0;
		}
		a.hacer(j, c);
		return 1;
	}

	public static void registrar(CommandDispatcher<CommandSourceStack> d) {
		d.register(literal("ayuda").executes(c -> con(c, (j, x) -> Ventanas.ayuda(j))));
		d.register(literal("menu").executes(c -> con(c, (j, x) -> MenuIvy.abrir(j))));
		d.register(literal("ciudad").executes(c -> con(c, (j, x) -> Bienvenida.alSpawn(j))));
		d.register(literal("salvaje").executes(c -> con(c, (j, x) -> Salvaje.viajar(j))));
		d.register(
			literal("noria")
				.executes(c -> con(c, (j, x) -> Noria.ir(j)))
				.then(literal("subir").executes(c -> con(c, (j, x) -> Noria.subir(j))))
				.then(literal("bajar").executes(c -> con(c, (j, x) -> Noria.bajar(j))))
		);
		d.register(
			literal("ivy")
				.executes(c -> con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&fMenciona a &dIvy &fen el chat o escribe &e/ivy <mensaje>"))))
				.then(argument("mensaje", StringArgumentType.greedyString()).executes(c -> con(c, (j, x) -> IvyChat.preguntar(j, StringArgumentType.getString(x, "mensaje")))))
		);
		var cuantas = IntegerArgumentType.integer(1, 1_000_000);
		d.register(
			literal("monedas")
				.executes(c -> con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&fTienes &e" + Parcelas.cuenta(j.getUUID()).monedas + " monedas"))))
				.then(literal("enviar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).then(argument("cuantas", cuantas).executes(c -> con(c, Comandos::enviar)))))
				.then(
					literal("dar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).then(argument("cuantas", cuantas).executes(Comandos::regalar)))
				)
		);
		d.register(literal("regalo").executes(c -> con(c, (j, x) -> Economia.recoger(j))));
		d.register(
			literal("calvomatica")
				.executes(c -> con(c, (j, x) -> Ventanas.calvomatica(j)))
				.then(literal("tirar").executes(c -> con(c, (j, x) -> Calvomatica.tirar(j))))
				.then(literal("premios").executes(c -> con(c, (j, x) -> Ventanas.premios(j))))
				.then(literal("auras").executes(c -> con(c, (j, x) -> Ventanas.auras(j))))
				.then(literal("aura").then(argument("cual", StringArgumentType.word()).executes(c -> con(c, Comandos::aura))))
		);
		d.register(literal("discord").executes(c -> con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&fEntra a ").append(Texto.enlace("&9&ndiscord.gg/Calvos", CalvosEnlaces.DISCORD))))));
		d.register(literal("calvas").executes(c -> con(c, (j, x) -> calvas(j))));

		var parcela = d.register(
			literal("parcela")
				.executes(c -> con(c, (j, x) -> miParcela(j)))
				.then(literal("elegir").executes(c -> con(c, (j, x) -> elegir(j))))
				.then(literal("lista").executes(c -> con(c, (j, x) -> Ventanas.parcelas(j))))
				.then(literal("ir").then(argument("numero", IntegerArgumentType.integer(1, Plano.PARCELAS.size())).executes(c -> con(c, Comandos::irA))))
				.then(literal("conseguir").executes(c -> con(c, (j, x) -> conseguir(j, null))))
				.then(literal("info").executes(c -> con(c, (j, x) -> info(j))))
				.then(literal("visitar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, Comandos::visitar))))
				.then(
					literal("amigo")
						.then(literal("añadir").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> amigo(j, x, true)))))
						.then(literal("quitar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> amigo(j, x, false)))))
				)
				.then(
					literal("abandonar")
						.executes(c -> con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&cSe borrará todo lo que hay en la parcela que pisas, sin vuelta atrás y sin devolver monedas. Para seguir: &e/parcela abandonar confirmar"))))
						.then(literal("confirmar").executes(c -> con(c, (j, x) -> abandonar(j))))
				)
				.then(
					literal("admin").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(
							literal("liberar").then(argument("numero", IntegerArgumentType.integer(1, Plano.PARCELAS.size())).executes(c -> liberar(c.getSource(), IntegerArgumentType.getInteger(c, "numero"))))
						)
				)
		);
		d.register(literal("p").executes(c -> con(c, (j, x) -> miParcela(j))).redirect(parcela));
	}

	private static ServerLevel ciudad() {
		return CalvosCraft.servidor().overworld();
	}

	private static void ir(ServerPlayer j, Plano.Parcela p) {
		BlockPos e = p.entrada();
		j.teleportTo(ciudad(), e.getX() + 0.5, e.getY(), e.getZ() + 0.5, Set.of(), 180, 0, true);
	}

	/** A la parcela; si hay varias, a elegir; si no hay ninguna, se da la primera. */
	public static void miParcela(ServerPlayer j) {
		List<Plano.Parcela> mias = Parcelas.de(j.getUUID());
		if (mias.isEmpty()) {
			conseguir(j, null);
		} else if (mias.size() == 1) {
			ir(j, mias.getFirst());
			j.sendSystemMessage(Texto.de("&aEstás en tu parcela, la número &e" + mias.getFirst().id()), true);
		} else {
			Ventanas.parcelas(j);
		}
	}

	private static void irA(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		Plano.Parcela p = Plano.PARCELAS.get(IntegerArgumentType.getInteger(c, "numero") - 1);
		if (Parcelas.puede(p.id(), j.getUUID())) {
			ir(j, p);
		}
	}

	/** @param elegida la que quiere, o null para darle la más céntrica del tamaño que le toca */
	private static void conseguir(ServerPlayer j, Plano.Parcela elegida) {
		Plano.Tamano t = Parcelas.siguiente(j.getUUID());
		if (t == null) {
			j.sendSystemMessage(Texto.aviso("&eYa tienes las tres parcelas. ¡A construir!"));
			return;
		}
		if (elegida != null && elegida.tamano() != t) {
			j.sendSystemMessage(Texto.aviso("&cAhora te toca una " + t.nombre + ", y esta es " + elegida.tamano().nombre + "."));
			return;
		}
		Plano.Parcela p = elegida != null ? elegida : Parcelas.primeraLibre(t);
		if (p == null || !Parcelas.libre(p)) {
			j.sendSystemMessage(Texto.aviso(elegida == null ? "&cNo quedan parcelas libres de ese tamaño. Avisa a un administrador." : "&cEsta parcela no está libre."));
			return;
		}
		if (!Parcelas.pagar(j.getUUID(), t.precio)) {
			j.sendSystemMessage(Texto.aviso("&cLa " + t.nombre + " cuesta &e" + t.precio + " monedas &cy tienes &e" + Parcelas.cuenta(j.getUUID()).monedas + "&c. Ivy te da más cada día."));
			return;
		}
		dar(j, p);
		ir(j, p);
	}

	private static void dar(ServerPlayer j, Plano.Parcela p) {
		String nombre = j.getGameProfile().name();
		Parcelas.recordar(j.getUUID(), nombre);
		Parcelas.asignar(p, j.getUUID());
		Carteles.escribir(ciudad(), p, nombre);
		j.sendSystemMessage(
			Texto.aviso("&a¡Esta parcela " + p.tamano().nombre + " es tuya! &fConstruye hacia arriba y hacia abajo. ").append(Texto.boton("&e/ayuda", "/ayuda", "&7Abrir el menú"))
		);
		Discord.ivy("🏠 **" + nombre + "** se ha quedado una parcela " + p.tamano().nombre);
	}

	private static void enviar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID id = pedido(j, c);
		int n = IntegerArgumentType.getInteger(c, "cuantas");
		if (id == null || id.equals(j.getUUID())) {
			return;
		}
		if (!Parcelas.pagar(j.getUUID(), n)) {
			j.sendSystemMessage(Texto.aviso("&cNo tienes tantas monedas."));
			return;
		}
		ingresar(id, n, j.getGameProfile().name());
		j.sendSystemMessage(Texto.aviso("&fHas enviado &e" + n + " monedas &fa " + Parcelas.nombre(id)));
	}

	private static void ingresar(UUID id, int n, String quien) {
		Parcelas.cambiar(id, q -> q.monedas += n);
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (otro != null) {
			otro.sendSystemMessage(Texto.aviso("&f" + quien + " te ha dado &e" + n + " monedas"));
		}
	}

	private static int regalar(CommandContext<CommandSourceStack> c) {
		UUID id = Parcelas.buscar(StringArgumentType.getString(c, "jugador"));
		if (id == null) {
			c.getSource().sendFailure(Texto.de("&cNo conozco a ese jugador."));
			return 0;
		}
		int n = IntegerArgumentType.getInteger(c, "cuantas");
		ingresar(id, n, "El servidor");
		c.getSource().sendSuccess(() -> Texto.aviso("&a" + n + " monedas para " + Parcelas.nombre(id)), true);
		return 1;
	}

	private static void aura(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		String cual = StringArgumentType.getString(c, "cual");
		if (cual.equals("ninguna")) {
			Parcelas.cambiar(j.getUUID(), q -> q.aura = null);
			j.sendSystemMessage(Texto.de("&7Aura apagada"), true);
		} else if (Parcelas.cuenta(j.getUUID()).auras.contains(cual)) {
			Parcelas.cambiar(j.getUUID(), q -> q.aura = cual);
			j.sendSystemMessage(Texto.de("&aAura puesta: &f" + Premios.aura(cual).nombre()), true);
		}
	}

	private static Plano.Parcela aqui(ServerPlayer j) {
		return j.level().dimension() == Level.OVERWORLD ? Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) : null;
	}

	private static void elegir(ServerPlayer j) {
		Plano.Parcela p = aqui(j);
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&cPonte encima del césped de la parcela que quieras."));
		} else {
			conseguir(j, p);
		}
	}

	private static void info(ServerPlayer j) {
		Plano.Parcela p = aqui(j);
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&7No estás en ninguna parcela."));
			return;
		}
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		String amigos = t == null || t.amigos.isEmpty() ? "ninguno" : String.join(", ", t.amigos.stream().map(Parcelas::nombre).sorted().toList());
		j.sendSystemMessage(Texto.aviso(t == null ? "&fParcela &e" + p.id() + "&f: &alibre" : "&fParcela &e" + p.id() + "&f de &6" + Parcelas.nombre(t.dueno) + "&f. Amigos: &7" + amigos));
	}

	private static UUID pedido(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		String nombre = StringArgumentType.getString(c, "jugador");
		UUID id = Parcelas.buscar(nombre);
		if (id == null) {
			j.sendSystemMessage(Texto.aviso("&cNo conozco a &f" + nombre + "&c. Tiene que haber entrado al menos una vez."));
		}
		return id;
	}

	private static void visitar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID id = pedido(j, c);
		if (id == null) {
			return;
		}
		List<Plano.Parcela> suyas = Parcelas.de(id);
		if (suyas.isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&c" + Parcelas.nombre(id) + " no tiene parcela."));
		} else {
			ir(j, suyas.getLast());
		}
	}

	private static void amigo(ServerPlayer j, CommandContext<CommandSourceStack> c, boolean poner) {
		if (Parcelas.de(j.getUUID()).isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&cPrimero consigue una parcela con &e/parcela"));
			return;
		}
		UUID id = pedido(j, c);
		if (id == null) {
			return;
		}
		String nombre = Parcelas.nombre(id);
		if (id.equals(j.getUUID())) {
			j.sendSystemMessage(Texto.aviso("&eTú ya mandas en lo tuyo."));
		} else if (poner) {
			Parcelas.ponerAmigo(j.getUUID(), id);
			j.sendSystemMessage(Texto.aviso("&a" + nombre + " ya puede construir contigo."));
			ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (otro != null) {
				otro.sendSystemMessage(Texto.aviso("&a" + j.getGameProfile().name() + " te deja construir en sus parcelas."));
			}
		} else {
			boolean estaba = Parcelas.quitarAmigo(j.getUUID(), id);
			j.sendSystemMessage(Texto.aviso(estaba ? "&e" + nombre + " ya no puede construir contigo." : "&c" + nombre + " no estaba en tu lista."));
		}
	}

	private static void abandonar(ServerPlayer j) {
		Plano.Parcela p = aqui(j);
		if (p == null || !Parcelas.de(j.getUUID()).contains(p)) {
			j.sendSystemMessage(Texto.aviso("&cPonte encima de la parcela tuya que quieras dejar."));
			return;
		}
		Vaciado.encolar(p);
		Parcelas.liberar(p);
		j.sendSystemMessage(Texto.aviso("&eHas dejado la parcela " + p.id() + ". Se está limpiando."));
	}

	private static int liberar(CommandSourceStack fuente, int numero) {
		Plano.Parcela p = Plano.PARCELAS.get(numero - 1);
		if (Parcelas.titulo(numero) == null) {
			fuente.sendFailure(Texto.de("&cLa parcela " + numero + " ya está libre."));
			return 0;
		}
		Vaciado.encolar(p);
		Parcelas.liberar(p);
		fuente.sendSuccess(() -> Texto.aviso("&aParcela " + numero + " liberada. Se está limpiando."), true);
		return 1;
	}

	static void calvas(ServerPlayer j) {
		j.sendSystemMessage(Texto.aviso("&6&lCazacalvas &7(muertes PvP)"));
		int puesto = 1;
		for (Map.Entry<UUID, Integer> e : Parcelas.topCalvas()) {
			j.sendSystemMessage(Texto.de("  &e" + puesto++ + ". &f" + Parcelas.nombre(e.getKey()) + " &7— &6" + e.getValue()));
		}
		if (puesto == 1) {
			j.sendSystemMessage(Texto.de("  &7Nadie ha perdido el pelo todavía."));
		}
	}
}
