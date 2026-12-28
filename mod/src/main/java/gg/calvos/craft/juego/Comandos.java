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
import gg.calvos.craft.ciudad.Plano;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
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
		d.register(literal("ayuda").executes(c -> con(c, (j, x) -> ayuda(j))));
		d.register(literal("menu").executes(c -> con(c, (j, x) -> MenuIvy.abrir(j))));
		d.register(literal("ciudad").executes(c -> con(c, (j, x) -> Bienvenida.alSpawn(j))));
		d.register(literal("salvaje").executes(c -> con(c, (j, x) -> Salvaje.viajar(j))));
		d.register(literal("discord").executes(c -> con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&fEntra a ").append(Texto.enlace("&9&ndiscord.gg/Calvos", CalvosEnlaces.DISCORD))))));
		d.register(literal("calvas").executes(c -> con(c, (j, x) -> calvas(j))));

		var parcela = d.register(
			literal("parcela")
				.executes(c -> con(c, (j, x) -> miParcela(j)))
				.then(literal("elegir").executes(c -> con(c, (j, x) -> elegir(j))))
				.then(literal("info").executes(c -> con(c, (j, x) -> info(j))))
				.then(literal("visitar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, Comandos::visitar))))
				.then(
					literal("amigo")
						.then(literal("añadir").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> amigo(j, x, true)))))
						.then(literal("quitar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> amigo(j, x, false)))))
				)
				.then(
					literal("abandonar")
						.executes(c -> con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&cSe borrará todo lo que hay en tu parcela y no se puede deshacer. Para seguir: &e/parcela abandonar confirmar"))))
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

	public static void miParcela(ServerPlayer j) {
		Plano.Parcela p = Parcelas.de(j.getUUID());
		if (p != null) {
			ir(j, p);
			j.sendSystemMessage(Texto.de("&aEstás en tu parcela, la número &e" + p.id()), true);
			return;
		}
		p = Parcelas.primeraLibre();
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&cNo quedan parcelas libres. Avisa a un administrador."));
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
		j.sendSystemMessage(Texto.aviso("&a¡La parcela &e" + p.id() + " &aes tuya! Todo el césped, de abajo a arriba. Solo tú puedes tocarla."));
		j.sendSystemMessage(Texto.sugerir("  &b[Añadir a un amigo]", "/parcela amigo añadir ", "&7Para construir juntos"));
		Discord.ivy("🏠 **" + nombre + "** se ha quedado la parcela " + p.id());
	}

	private static Plano.Parcela aqui(ServerPlayer j) {
		return j.level().dimension() == Level.OVERWORLD ? Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) : null;
	}

	private static void elegir(ServerPlayer j) {
		Plano.Parcela p = aqui(j);
		Plano.Parcela mia = Parcelas.de(j.getUUID());
		if (mia != null) {
			j.sendSystemMessage(Texto.aviso("&cYa tienes la parcela " + mia.id() + ". Solo se puede tener una."));
		} else if (p == null) {
			j.sendSystemMessage(Texto.aviso("&cPonte encima del césped de la parcela que quieras."));
		} else if (Parcelas.titulo(p.id()) != null || Vaciado.enMarcha(p)) {
			j.sendSystemMessage(Texto.aviso("&cEsta parcela no está libre."));
		} else {
			dar(j, p);
		}
	}

	private static void info(ServerPlayer j) {
		Plano.Parcela p = aqui(j);
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&7No estás en ninguna parcela. Quedan &a" + Parcelas.libres() + " &7libres."));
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
		Plano.Parcela p = Parcelas.de(id);
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&c" + Parcelas.nombre(id) + " no tiene parcela."));
		} else {
			ir(j, p);
		}
	}

	private static void amigo(ServerPlayer j, CommandContext<CommandSourceStack> c, boolean poner) {
		Plano.Parcela p = Parcelas.de(j.getUUID());
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&cPrimero consigue una parcela con &e/parcela"));
			return;
		}
		UUID id = pedido(j, c);
		if (id == null) {
			return;
		}
		String nombre = Parcelas.nombre(id);
		if (id.equals(j.getUUID())) {
			j.sendSystemMessage(Texto.aviso("&eTú ya mandas en tu parcela."));
		} else if (poner) {
			Parcelas.ponerAmigo(p, id);
			j.sendSystemMessage(Texto.aviso("&a" + nombre + " ya puede construir en tu parcela."));
			ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (otro != null) {
				otro.sendSystemMessage(Texto.aviso("&a" + j.getGameProfile().name() + " te deja construir en su parcela, la &e" + p.id()));
			}
		} else {
			boolean estaba = Parcelas.quitarAmigo(p, id);
			j.sendSystemMessage(Texto.aviso(estaba ? "&e" + nombre + " ya no puede construir en tu parcela." : "&c" + nombre + " no estaba en tu lista."));
		}
	}

	private static void abandonar(ServerPlayer j) {
		Plano.Parcela p = Parcelas.de(j.getUUID());
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&cNo tienes parcela."));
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

	private static void ayuda(ServerPlayer j) {
		String[][] lineas = {
			{"/menu", "el menú de Ivy: regalo diario, cura y viajes"},
			{"/parcela", "tu terreno: lo consigues o vuelves a él"},
			{"/parcela elegir", "quedarte la parcela libre en la que estás"},
			{"/parcela amigo añadir ", "dejar que alguien construya contigo"},
			{"/parcela visitar ", "ver la parcela de otro"},
			{"/ciudad", "volver a la plaza"},
			{"/salvaje", "aparecer en un sitio al azar del mundo"},
			{"/sethome ", "guardar un sitio, y /home para volver"},
			{"/tpa ", "pedir ir con un amigo"},
			{"/calvas", "quién ha matado más"},
			{"/skin set mojang skin ", "ponerte la skin de otro nombre"},
			{"/discord", "la comunidad"},
		};
		j.sendSystemMessage(Texto.aviso("&6&lAYUDA &7(haz clic en un comando)"));
		for (String[] l : lineas) {
			MutableComponent c = Texto.sugerir(" &e" + l[0].trim(), l[0], "&7Clic para escribirlo");
			j.sendSystemMessage(c.append(Texto.de(" &8» &7" + l[1])));
		}
	}
}
