package gg.calvos.craft.juego;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Lo que quita /clear, para poder devolverlo con un botón o con «/clear deshacer».
 * Va en el archivo de quien lo ha perdido, junto a su inventario: así un apagón no puede duplicar ni perder nada entre los dos.
 */
public final class Deshacer {
	/** Los últimos que se guardan de cada jugador. */
	private static final int GUARDADOS = 5;
	/** Para lo que no estaba en un hueco del inventario: lo que se llevaba en el cursor o en las casillas de fabricar. */
	private static final int SIN_HUECO = 255;

	/** Qué inventario era. Lo creado en una parcela y lo de una partida no pueden acabar en el de supervivencia. */
	private enum Donde {
		SUYO, PARCELA, PARTIDA;

		static final Codec<Donde> CODEC = Codec.STRING.xmap(Donde::valueOf, Donde::name);

		static Donde de(ServerPlayer j) {
			return Juegos.juega(j) ? PARTIDA : Obra.activa(j) ? PARCELA : SUYO;
		}
	}

	/** @param numero el del comando, igual para todos los que vació a la vez; @param quien lo ejecutó, si no fue la consola */
	private record Vaciado(int numero, long cuando, Optional<UUID> quien, Donde donde, List<ItemStackWithSlot> objetos) {
		static final Codec<Vaciado> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("numero").forGetter(Vaciado::numero), Codec.LONG.fieldOf("cuando").forGetter(Vaciado::cuando),
			UUIDUtil.STRING_CODEC.optionalFieldOf("quien").forGetter(Vaciado::quien), Donde.CODEC.fieldOf("donde").forGetter(Vaciado::donde),
			Baul.tolerante(ItemStackWithSlot.CODEC).fieldOf("objetos").forGetter(Vaciado::objetos)
		).apply(i, Vaciado::new));
	}

	private static final AttachmentType<List<Vaciado>> TIPO = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "vaciados"), b -> b.persistent(Baul.tolerante(Vaciado.CODEC)).copyOnDeath()
	);

	/** Los que ha vaciado el comando que se está ejecutando. */
	private static final List<ServerPlayer> AHORA = new ArrayList<>();
	private static int numero;

	private Deshacer() {
	}

	public static void registrar() {
		// Con cargar la clase basta, pero antes de que entre nadie.
	}

	/** Después de los comandos de Minecraft: se añade al suyo, con sus mismos permisos. */
	static void registrar(CommandDispatcher<CommandSourceStack> d) {
		d.register(Commands.literal("clear").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(
			Commands.literal("deshacer").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(c -> elUltimo(c.getSource()))
				.then(
					Commands.argument("jugadores", EntityArgument.players())
						.executes(c -> deshacer(c.getSource(), EntityArgument.getPlayers(c, "jugadores"), 0))
						.then(Commands.argument("numero", IntegerArgumentType.integer(1))
							.executes(c -> deshacer(c.getSource(), EntityArgument.getPlayers(c, "jugadores"), IntegerArgumentType.getInteger(c, "numero"))))
				)
		));
	}

	private static List<Vaciado> de(ServerPlayer j) {
		return j.getAttachedOrElse(TIPO, List.of());
	}

	private static void apuntar(ServerPlayer j, List<Vaciado> l) {
		if (l.isEmpty()) {
			j.removeAttached(TIPO);
		} else {
			j.setAttached(TIPO, List.copyOf(l));
		}
	}

	// ---- Vaciar ----

	/**
	 * El Centinela, las torretas y el instrumento que se prueba se quedan: su dueño los recibiría otra vez al momento.
	 * @param hacer quita lo que cumpla eso y dice cuánto ha quitado
	 */
	public static int vaciar(CommandSourceStack quien, ServerPlayer j, Predicate<ItemStack> cuales, ToIntFunction<Predicate<ItemStack>> hacer) {
		List<ItemStackWithSlot> antes = foto(j);
		int n = hacer.applyAsInt(i -> !ObjetoBase.es(i) && cuales.test(i));
		if (n <= 0) {
			return n;
		}
		List<ItemStackWithSlot> ahora = foto(j), faltan = new ArrayList<>();
		for (int i = 0; i < antes.size(); i++) {
			ItemStack habia = antes.get(i).stack();
			int quitados = habia.getCount() - ahora.get(i).stack().getCount();
			if (quitados > 0) {
				faltan.add(new ItemStackWithSlot(antes.get(i).slot(), habia.copyWithCount(quitados)));
			}
		}
		if (AHORA.isEmpty()) {
			numero = ThreadLocalRandom.current().nextInt(100_000, 1_000_000);
		}
		AHORA.add(j);
		List<Vaciado> l = new ArrayList<>(de(j));
		l.add(new Vaciado(numero, System.currentTimeMillis(), Optional.ofNullable(quien.getPlayer()).map(ServerPlayer::getUUID), Donde.de(j), faltan));
		apuntar(j, l.subList(Math.max(0, l.size() - GUARDADOS), l.size()));
		return n;
	}

	/** Lo que alcanza /clear, siempre en el mismo orden y también lo vacío. */
	private static List<ItemStackWithSlot> foto(ServerPlayer j) {
		Inventory lleva = j.getInventory();
		Container mesa = j.inventoryMenu.getCraftSlots();
		return Stream.concat(
			IntStream.range(0, lleva.getContainerSize()).mapToObj(i -> new ItemStackWithSlot(i, lleva.getItem(i).copy())),
			Stream.concat(IntStream.range(0, mesa.getContainerSize()).mapToObj(mesa::getItem), Stream.of(j.containerMenu.getCarried())).map(i -> new ItemStackWithSlot(SIN_HUECO, i.copy()))
		).toList();
	}

	/** Debajo de lo que dice Minecraft, el botón. */
	public static void ofrecer(CommandSourceStack quien) {
		if (AHORA.isEmpty()) {
			return;
		}
		int este = numero;
		String cual = AHORA.size() == 1 ? AHORA.getFirst().getScoreboardName() : "@a";
		AHORA.clear();
		ServerPlayer j = quien.getPlayer();
		quien.sendSuccess(() -> Texto.aviso("&f¿Ha sido por error? ").append(
			j == null || Bedrock.es(j) ? Texto.de("&fPuedes deshacerlo con &e/clear deshacer")
				: Administracion.enChat("&e[Deshacer]", "/clear deshacer " + cual + " " + este, "&7Devuelve cada objeto a su hueco.\n&7También con &e/clear deshacer")
		), false);
	}

	/** Al empezar o acabar una partida, o al cambiar lo que se lleva en ella: esos objetos ya no sirven. */
	static void olvidarPartida(ServerPlayer j) {
		if (de(j).stream().anyMatch(v -> v.donde == Donde.PARTIDA)) {
			apuntar(j, de(j).stream().filter(v -> v.donde != Donde.PARTIDA).toList());
		}
	}

	// ---- Deshacer ----

	/** El último que ha hecho quien lo pide, sea de quien sea. */
	private static int elUltimo(CommandSourceStack quien) {
		List<ServerPlayer> todos = quien.getServer().getPlayerList().getPlayers();
		Optional<UUID> yo = Optional.ofNullable(quien.getPlayer()).map(ServerPlayer::getUUID);
		Optional<Vaciado> mio = todos.stream().flatMap(j -> de(j).stream()).filter(v -> v.quien.equals(yo)).max(Comparator.comparingLong(Vaciado::cuando));
		if (mio.isPresent()) {
			return deshacer(quien, todos.stream().filter(j -> de(j).stream().anyMatch(v -> v.numero == mio.get().numero)).toList(), mio.get().numero);
		}
		quien.sendSystemMessage(Texto.aviso("&cNo hay nada que deshacer. &fPara recuperar los objetos de un jugador, escribe &e/clear deshacer Nick &fcuando esté en línea."));
		return 0;
	}

	/** @param cual el número del comando, o 0 para el último de cada uno */
	private static int deshacer(CommandSourceStack quien, Collection<ServerPlayer> de, int cual) {
		int hechos = 0;
		for (ServerPlayer j : de) {
			Vaciado v = de(j).stream().filter(x -> cual == 0 || x.numero == cual).reduce((a, b) -> b).orElse(null);
			if (v != null) {
				hechos += devolver(quien, j, v);
			} else if (de.size() == 1) {
				quien.sendSystemMessage(Texto.aviso("&c" + (cual == 0 ? nombre(quien, j, "No tienes", "no tiene") + " objetos que recuperar." : "Ya no quedan objetos que recuperar de ese comando.")));
			}
		}
		if (hechos == 0 && de.size() > 1) {
			quien.sendSystemMessage(Texto.aviso("&cNo hay objetos que recuperar entre los jugadores en línea."));
		}
		return hechos;
	}

	private static String nombre(CommandSourceStack quien, ServerPlayer j, String yo, String otro) {
		return quien.getPlayer() == j ? yo : j.getScoreboardName() + " " + otro;
	}

	/** @return 1 si ha recuperado algo */
	private static int devolver(CommandSourceStack quien, ServerPlayer j, Vaciado v) {
		String n = j.getScoreboardName();
		String pega = !Sesion.iniciada(j) ? n + " aún no ha iniciado sesión. Inténtalo cuando lo haga."
			: !j.isAlive() ? n + " aún no ha reaparecido. Inténtalo cuando lo haga."
			: v.donde == Donde.PARCELA && !Obra.activa(j) ? "Esos objetos son del modo creativo de la parcela. " + nombre(quien, j, "Actívalo", "debe activarlo") + " antes de recuperarlos."
			: null;
		if (pega != null) {
			quien.sendSystemMessage(Texto.aviso("&c" + pega));
			return 0;
		}
		List<ItemStackWithSlot> vuelven = v.objetos.stream().filter(i -> !repetido(j, i.stack())).toList();
		int todos = contar(v.objetos), repetidos = todos - contar(vuelven);
		// Mientras crea o juega lleva otro inventario: lo suyo vuelve al que tiene guardado.
		Donde ahora = Donde.de(j);
		boolean guardado = v.donde == Donde.SUYO && ahora != Donde.SUYO;
		List<ItemStackWithSlot> sobran;
		if (guardado) {
			Obra.Estado antes = ahora == Donde.PARTIDA ? Juegos.guardado(j) : Obra.guardado(j);
			SimpleContainer suyo = new SimpleContainer(j.getInventory().getContainerSize());
			antes.objetos().stream().filter(i -> i.isValidInContainer(suyo.getContainerSize())).forEach(i -> suyo.setItem(i.slot(), i.stack().copy()));
			sobran = colocar(suyo, vuelven);
			Obra.Estado con = antes.con(IntStream.range(0, suyo.getContainerSize()).filter(i -> !suyo.getItem(i).isEmpty()).mapToObj(i -> new ItemStackWithSlot(i, suyo.getItem(i))).toList());
			if (ahora == Donde.PARTIDA) {
				Juegos.guardar(j, con);
			} else {
				Obra.guardar(j, con);
			}
		} else {
			sobran = colocar(j.getInventory(), vuelven);
			j.containerMenu.broadcastChanges();
			j.inventoryMenu.slotsChanged(j.getInventory());
		}
		int faltan = contar(sobran);
		boolean alBaul = v.donde == Donde.SUYO;
		// Lo que no cabe de lo creado no puede ir al baúl: espera a que haya sitio.
		List<Vaciado> quedan = new ArrayList<>(de(j));
		int sitio = quedan.indexOf(v);
		if (alBaul || sobran.isEmpty()) {
			quedan.remove(sitio);
		} else {
			quedan.set(sitio, new Vaciado(v.numero, v.cuando, v.quien, v.donde, sobran));
		}
		apuntar(j, quedan);
		if (alBaul && faltan > 0) {
			Baul.recibir(j, sobran.stream().map(ItemStackWithSlot::stack).toList());
		}
		contarlo(quien, j, todos - repetidos - (alBaul ? 0 : faltan), faltan, repetidos, guardado, alBaul);
		return 1;
	}

	private static void contarlo(CommandSourceStack quien, ServerPlayer j, int vuelven, int faltan, int repetidos, boolean guardado, boolean alBaul) {
		boolean yo = quien.getPlayer() == j;
		MutableComponent m = Texto.aviso(vuelven == 0 ? "&f" + nombre(quien, j, "No has recuperado", "no ha recuperado") + " ningún objeto."
			: "&a" + nombre(quien, j, "Has recuperado", "ha recuperado") + " " + objetos(vuelven) + (guardado ? "&f, en " + (yo ? "tu" : "su") + " inventario de supervivencia." : "."));
		if (faltan > 0 && !alBaul) {
			m.append(Texto.de("&f " + (faltan == 1 ? "Falta 1 que no cabe" : "Faltan " + faltan + " que no caben") + ": libera huecos y repite &e/clear deshacer" + (yo ? "" : " " + j.getScoreboardName()) + "&f."));
		} else if (faltan > 0 && !yo) {
			m.append(Texto.de("&f " + (faltan == 1 ? "Uno no cabía y está" : faltan + " no cabían y están") + " en su baúl."));
		}
		if (repetidos > 0) {
			m.append(Texto.de("&f " + (repetidos == 1 ? "1 objeto no vuelve porque ya se ha entregado otro igual" : repetidos + " objetos no vuelven porque ya se han entregado otros iguales") + " en el Taller."));
		}
		quien.sendSuccess(() -> m, !yo);
		if (!yo && vuelven > 0) {
			j.sendSystemMessage(Texto.aviso("&aUn administrador te ha devuelto " + objetos(vuelven) + (guardado ? "&f. Los tendrás al volver a supervivencia." : ".")));
		}
		if (alBaul && faltan > 0) {
			j.sendSystemMessage(Baul.aviso(j, faltan == 1 ? "El objeto que no cabía está" : "Los objetos que no cabían están"));
		}
	}

	private static String objetos(int n) {
		return n == 1 ? "1 objeto" : Texto.numero(n) + " objetos";
	}

	private static int contar(List<ItemStackWithSlot> l) {
		return l.stream().mapToInt(i -> i.stack().getCount()).sum();
	}

	/** Si después de perderlo se lo han vuelto a entregar en su tienda: la anterior ya no vale, o tendría dos. */
	private static boolean repetido(ServerPlayer j, ItemStack i) {
		UUID dueno = Armas.dueno(i);
		return dueno != null ? !Armas.suya(dueno, i) : Feria.repetido(j, i) || Personales.anulada(i);
	}

	/** Cada uno a su hueco o, si está ocupado, a otro. @return lo que no cabe */
	private static List<ItemStackWithSlot> colocar(Container en, List<ItemStackWithSlot> cosas) {
		List<ItemStackWithSlot> sobran = new ArrayList<>();
		for (ItemStackWithSlot i : cosas) {
			ItemStack resto = i.stack().copy();
			if (i.isValidInContainer(en.getContainerSize())) {
				juntar(en, i.slot(), resto);
			}
			if (!resto.isEmpty()) {
				sobran.add(new ItemStackWithSlot(i.slot(), resto));
			}
		}
		for (ItemStackWithSlot i : sobran) {
			for (boolean libre : new boolean[] {false, true}) {
				for (int n = 0; n < Inventory.INVENTORY_SIZE && !i.stack().isEmpty(); n++) {
					if (en.getItem(n).isEmpty() == libre) {
						juntar(en, n, i.stack());
					}
				}
			}
		}
		sobran.removeIf(i -> i.stack().isEmpty());
		return sobran;
	}

	/** Deja en ese hueco lo que quepa y se lo quita al montón. */
	private static void juntar(Container en, int hueco, ItemStack monton) {
		ItemStack hay = en.getItem(hueco);
		if (hay.isEmpty()) {
			en.setItem(hueco, monton.split(monton.getMaxStackSize()));
		} else if (ItemStack.isSameItemSameComponents(hay, monton)) {
			int pasa = Math.min(monton.getCount(), hay.getMaxStackSize() - hay.getCount());
			if (pasa > 0) {
				hay.grow(pasa);
				monton.shrink(pasa);
				en.setChanged();
			}
		}
	}
}
