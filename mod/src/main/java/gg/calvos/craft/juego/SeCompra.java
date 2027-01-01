package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Lo que los jugadores buscan: cada uno dice qué quiere y cuánto paga, y otro se lo trae. Las monedas se apartan al pedirlo y vuelven si se retira o nadie lo trae a tiempo.
 * Quien entrega cobra lo mismo que al vender en {@link Puestos}, con la misma comisión.
 */
public final class SeCompra {
	static final String TITULO = "Se compra", PEDIR = "¿Qué buscas?", CUANTO = "Tu pedido";
	private static final int A_LA_VEZ = 3, DIAS = 14, MONTONES = 9, PRECIO_MAXIMO = 50_000;

	/** Un pedido, tal y como se guarda. */
	static final class Pedido {
		int numero;
		UUID dueno;
		String item;
		int cuantos;
		int precio;
		long dia;
		/** Quién lo ha traído; desde entonces espera a que lo recoja su dueño. */
		UUID trae;

		Item objeto() {
			return BuiltInRegistries.ITEM.getOptional(Identifier.parse(this.item)).orElse(Items.AIR);
		}
	}

	private record Tema(String nombre, List<Item> cosas) {
	}

	/** Lo que más se busca; para lo demás basta con tener uno en la mano. */
	private static final List<Tema> CATALOGO = List.of(
		new Tema("Construcción", List.of(Items.STONE, Items.DEEPSLATE, Items.BRICKS, Items.SAND, Items.CLAY_BALL, Items.GLASS, Items.QUARTZ_BLOCK, Items.OBSIDIAN)),
		new Tema("Naturaleza", List.of(Items.OAK_LOG, Items.SPRUCE_LOG, Items.BIRCH_LOG, Items.DARK_OAK_LOG, Items.CHERRY_LOG, Items.BAMBOO, Items.MOSS_BLOCK, Items.SUGAR_CANE)),
		new Tema("Minerales", List.of(Items.COAL, Items.IRON_INGOT, Items.COPPER_INGOT, Items.GOLD_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.DIAMOND, Items.EMERALD)),
		new Tema("Criaturas", List.of(Items.BONE, Items.STRING, Items.GUNPOWDER, Items.LEATHER, Items.SLIME_BALL, Items.ENDER_PEARL, Items.BLAZE_ROD, Items.WOOL.pick(DyeColor.WHITE)))
	);

	private SeCompra() {
	}

	// ---- Los pedidos ----

	private static List<Pedido> todos() {
		return Parcelas.pedidos();
	}

	private static Pedido de(int numero) {
		return todos().stream().filter(p -> p.numero == numero && p.objeto() != Items.AIR).findFirst().orElse(null);
	}

	private static List<Pedido> suyos(UUID id) {
		return todos().stream().filter(p -> p.dueno.equals(id) && p.objeto() != Items.AIR).toList();
	}

	/** Los que puede atender ese jugador, del más nuevo al más antiguo. */
	static List<Pedido> abiertos(UUID quien) {
		return todos().reversed().stream().filter(p -> p.trae == null && !p.dueno.equals(quien) && p.objeto() != Items.AIR).toList();
	}

	static int cobra(int precio) {
		return precio - precio * Puestos.COMISION / 100;
	}

	/** Lo que está tal cual, sin nombre ni encantamientos. */
	static int tiene(ServerPlayer j, Item item) {
		ItemStack limpio = new ItemStack(item);
		return j.getInventory().getNonEquipmentItems().stream().filter(i -> ItemStack.isSameItemSameComponents(i, limpio)).mapToInt(ItemStack::getCount).sum();
	}

	static void quitar(ServerPlayer j, Item item, int cuantos) {
		ItemStack limpio = new ItemStack(item);
		int quedan = cuantos;
		for (ItemStack i : j.getInventory().getNonEquipmentItems()) {
			if (quedan > 0 && ItemStack.isSameItemSameComponents(i, limpio)) {
				int n = Math.min(quedan, i.getCount());
				i.shrink(n);
				quedan -= n;
			}
		}
	}

	/** Cada minuto: lo que nadie ha traído a tiempo devuelve sus monedas. */
	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % 1200 != 600) {
			return;
		}
		for (Pedido p : List.copyOf(todos())) {
			if (p.trae == null && Economia.hoy() - p.dia >= DIAS) {
				devolver(p);
				ServerPlayer j = s.getPlayerList().getPlayer(p.dueno);
				String que = "Nadie ha traído lo que buscabas. Recuperas ¤" + Texto.numero(p.precio);
				Buzon.dejar(p.dueno, "mercado", "Tu pedido ha caducado", que, "/mercado encargos");
				if (j != null) {
					Notificaciones.decir(j, Notificaciones.Tipo.VENTAS, Texto.aviso("&f" + que + "."));
				}
			}
		}
	}

	private static void devolver(Pedido p) {
		todos().remove(p);
		Traspasos.entra(p.dueno, p.precio);
		if (p.dia == Economia.hoy()) {
			Traspasos.pagado(p.dueno, -p.precio);
		}
		Parcelas.cambiar(p.dueno, c -> c.monedas += p.precio);
	}

	// ---- Las ventanas ----

	private static MutableComponent nombre(Pedido p) {
		return nombre(p.objeto(), p.cuantos);
	}

	private static MutableComponent nombre(Item item, int cuantos) {
		return Component.empty().append(new ItemStack(item).getHoverName()).append(cuantos > 1 ? " ×" + cuantos : "");
	}

	/** El nombre del objeto lo pone cada juego en su idioma. */
	private static ActionButton boton(Item item, Component nombre, String ayuda, int ancho, Action accion) {
		return new ActionButton(new CommonButtonData(Marca.poner(Component.empty().append(nombre), "icono=" + icono(item)), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(accion));
	}

	private static String icono(Item item) {
		Identifier id = BuiltInRegistries.ITEM.getKey(item);
		return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
	}

	private static void mostrar(ServerPlayer j, String titulo, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, String vuelve, int columnas) {
		Ventanas.abrir(j, "&2&l" + titulo, true, DialogAction.CLOSE, cuerpo, campos, botones, Ventanas.boton(vuelve == null ? "Cerrar" : "Volver", null, 120, vuelve == null ? null : Ventanas.orden(vuelve)), columnas);
	}

	private static List<DialogBody> cuerpo(String aviso, DialogBody... resto) {
		List<DialogBody> l = new ArrayList<>();
		if (aviso != null) {
			l.add(Ventanas.texto(aviso));
		}
		l.addAll(List.of(resto));
		return l;
	}

	private static boolean puede(ServerPlayer j) {
		return Sesion.iniciada(j) && !Obra.impideVender(j) && Proteccion.ciudad(j);
	}

	static void abrir(ServerPlayer j) {
		abrir(j, null);
	}

	private static void abrir(ServerPlayer j, String aviso) {
		if (!puede(j)) {
			return;
		}
		UUID id = j.getUUID();
		List<Pedido> ajenos = abiertos(id), mios = suyos(id);
		List<ActionButton> l = new ArrayList<>();
		if (mios.size() < A_LA_VEZ && Economia.veterano(j)) {
			l.add(Ventanas.principal(Ventanas.boton("writable_book", "&fPedir un objeto", "&7Di qué buscas y cuánto pagas", 220, Ventanas.orden("/mercado pedir"))));
		}
		for (Pedido p : mios) {
			l.add(boton(p.objeto(), nombre(p), p.trae != null ? "&aListo para recoger" : "&7Tu pedido · &e¤" + Texto.numero(p.precio), 220, Ventanas.orden("/mercado encargo " + p.numero)));
		}
		for (Pedido p : ajenos.subList(0, Math.min(24, ajenos.size()))) {
			boolean lleva = tiene(j, p.objeto()) >= p.cuantos;
			l.add(boton(p.objeto(), nombre(p), "&7Pide " + Parcelas.nombre(p.dueno) + " · " + (lleva ? "&a" : "&e") + "cobras ¤" + Texto.numero(cobra(p.precio)), 220, Ventanas.orden("/mercado encargo " + p.numero)));
		}
		String que = !Economia.veterano(j) ? "&fPodrás pedir y entregar tras " + Economia.HORAS + " horas de juego." : ajenos.isEmpty() ? "&fNadie más busca nada ahora. Pide lo que necesites y otro jugador podrá traértelo." : "&fElige un pedido para entregarlo y cobrar.";
		mostrar(j, TITULO, cuerpo(aviso, Ventanas.texto(que)), List.of(), l, Mostrador.aMano(j, "mercado") ? "/mercado" : null, l.size() > 5 ? 2 : 1);
	}

	/** Qué se busca: lo más corriente, por temas, o lo que se tiene en la mano. */
	private static void elegir(ServerPlayer j) {
		if (!puede(j)) {
			return;
		}
		List<ActionButton> l = new ArrayList<>();
		ItemStack mano = j.getMainHandItem();
		if (vale(mano)) {
			l.add(boton(mano.getItem(), Component.literal("Más: ").append(mano.getHoverName()), "&7Lo que tienes en la mano", 220, Ventanas.orden("/mercado pedir " + BuiltInRegistries.ITEM.getKey(mano.getItem()))));
		}
		for (Tema t : CATALOGO) {
			l.addAll(Ventanas.grupo(t.nombre, t.cosas.stream().map(i -> boton(i, new ItemStack(i).getHoverName(), null, 94, Ventanas.orden("/mercado pedir " + BuiltInRegistries.ITEM.getKey(i)))).toList()));
		}
		mostrar(j, PEDIR, List.of(Ventanas.texto("&fElige un objeto. Si no está en la lista, sostén uno igual en la mano y vuelve a esta ventana.")), List.of(), l, "/mercado encargos", 4);
	}

	/** Solo lo que es igual para todos: sin nombre, encantamientos, desgaste ni nada dentro. */
	private static boolean vale(ItemStack i) {
		return !i.isEmpty() && Recompensas.dueno(i) == null && !ObjetoBase.es(i) && ItemStack.isSameItemSameComponents(i, new ItemStack(i.getItem()));
	}

	private static void cuanto(ServerPlayer j, Identifier cual, String error) {
		Item item = BuiltInRegistries.ITEM.getOptional(cual).orElse(Items.AIR);
		if (!puede(j) || item == Items.AIR || !permitido(j, item)) {
			return;
		}
		if (!Economia.veterano(j)) {
			abrir(j);
			return;
		}
		int tope = tope(item);
		mostrar(j, CUANTO, cuerpo(error == null ? null : "&c" + error, Ventanas.ficha(new ItemStack(item), "&fPagas al hacer el pedido. Si nadie lo trae en " + DIAS + " días o lo retiras, recuperas tus monedas.\n&7Tienes ¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas) + ".")),
			List.of(Ventanas.campo("cuantos", "Cantidad, hasta " + tope, 4), Ventanas.campo("precio", "Monedas por el lote completo", 6)),
			List.of(Ventanas.principal(Ventanas.boton("emerald", "&fHacer el pedido", null, 220, Ventanas.plantilla("mercado pedido " + cual + " $(cuantos) $(precio)")))), "/mercado pedir", 1);
	}

	/** De la lista o de su mano: escribir el comando a mano no deja pedir otra cosa. */
	private static boolean permitido(ServerPlayer j, Item item) {
		return CATALOGO.stream().anyMatch(t -> t.cosas.contains(item)) || j.getInventory().getNonEquipmentItems().stream().anyMatch(i -> i.is(item) && vale(i));
	}

	private static int tope(Item item) {
		return MONTONES * new ItemStack(item).getMaxStackSize();
	}

	private static int numero(String t) {
		try {
			return Integer.parseInt(t.strip());
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static void pedir(ServerPlayer j, Identifier cual, String datos) {
		Item item = BuiltInRegistries.ITEM.getOptional(cual).orElse(Items.AIR);
		if (!puede(j) || item == Items.AIR || !permitido(j, item) || !Economia.veterano(j)) {
			return;
		}
		UUID id = j.getUUID();
		String[] d = datos.strip().split("\\s+");
		int cuantos = d.length == 2 ? numero(d[0]) : 0, precio = d.length == 2 ? numero(d[1]) : 0, tope = tope(item);
		String pega = suyos(id).size() >= A_LA_VEZ ? "Ya tienes " + A_LA_VEZ + " pedidos."
			: cuantos < 1 || cuantos > tope ? "Escribe una cantidad entre 1 y " + tope + "."
			: precio < 1 || precio > PRECIO_MAXIMO ? "Escribe un precio entre ¤1 y ¤" + Texto.numero(PRECIO_MAXIMO) + "."
			: Parcelas.cuenta(id).monedas < precio ? "Te faltan ¤" + Texto.numero(precio - Parcelas.cuenta(id).monedas) + "."
			: Traspasos.impidePagar(id, precio);
		if (pega != null || !Parcelas.pagar(id, precio, null)) {
			cuanto(j, cual, pega);
			return;
		}
		Traspasos.sale(id, precio);
		Traspasos.pagado(id, precio);
		Pedido p = new Pedido();
		p.numero = todos().stream().mapToInt(x -> x.numero).max().orElse(0) + 1;
		p.dueno = id;
		p.item = cual.toString();
		p.cuantos = cuantos;
		p.precio = precio;
		p.dia = Economia.hoy();
		todos().add(p);
		Parcelas.guardar();
		sonar(j, 1);
		abrir(j, "&aPedido hecho. &fTe avisaremos cuando alguien lo traiga.");
	}

	private static void sonar(ServerPlayer j, float tono) {
		j.level().playSound(null, j.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 0.6F, tono);
	}

	/** El de otro, para traérselo; el propio, para recogerlo o retirarlo. */
	private static void ver(ServerPlayer j, int numero, String aviso) {
		Pedido p = de(numero);
		if (!puede(j)) {
			return;
		}
		boolean mio = p != null && p.dueno.equals(j.getUUID());
		if (p == null || p.trae != null && !mio) {
			abrir(j, "&cEse pedido ya no está disponible.");
			return;
		}
		ItemStack i = new ItemStack(p.objeto());
		if (mio) {
			mostrar(j, TITULO, cuerpo(aviso, Ventanas.ficha(i, p.trae != null ? "&aTu pedido está listo. &fLo ha traído &e" + Parcelas.nombre(p.trae) + "&f.\n&fCantidad: &e" + p.cuantos : "&fCantidad: &e" + p.cuantos + "\n&fPagas: &e¤" + Texto.numero(p.precio))), List.of(), List.of(
				p.trae != null ? Ventanas.principal(Ventanas.boton("chest", "&fRecoger", null, 220, Ventanas.orden("/mercado recoger " + numero)))
					: Ventanas.boton("barrier", "&fRetirar el pedido", "&7Recuperas tus monedas", 220, Ventanas.orden("/mercado cancelar " + numero))
			), "/mercado encargos", 1);
			return;
		}
		int lleva = tiene(j, p.objeto());
		mostrar(j, TITULO, cuerpo(aviso, Ventanas.ficha(i, "&fPide: &e" + Parcelas.nombre(p.dueno) + "\n&fCantidad: &e" + p.cuantos + "\n&fRecibes: &e¤" + Texto.numero(cobra(p.precio))), Ventanas.barra(Math.min(lleva, p.cuantos), p.cuantos, "&fTienes " + lleva + " de " + p.cuantos + ".")), List.of(), List.of(
			lleva >= p.cuantos ? Ventanas.principal(Ventanas.boton("emerald", "&fEntregar", null, 220, Ventanas.orden("/mercado entregar " + numero))) : Ventanas.boton("emerald", "&7Entregar", "&7Te faltan " + (p.cuantos - lleva), 220, null)
		), "/mercado encargos", 1);
	}

	private static void entregar(ServerPlayer j, int numero) {
		Pedido p = de(numero);
		UUID id = j.getUUID();
		if (!puede(j) || p == null || p.trae != null || p.dueno.equals(id) || tiene(j, p.objeto()) < p.cuantos) {
			ver(j, numero, null);
			return;
		}
		if (!Economia.veterano(j)) {
			ver(j, numero, "&cDisponible tras " + Economia.HORAS + " horas de juego.");
			return;
		}
		int cobra = cobra(p.precio);
		String impide = Traspasos.impideCobrar(id, cobra);
		if (impide != null) {
			ver(j, numero, "&c" + impide);
			return;
		}
		quitar(j, p.objeto(), p.cuantos);
		p.trae = id;
		Parcelas.anotar("Comisión entre jugadores", cobra - p.precio);
		Traspasos.entra(id, cobra);
		Traspasos.cobrado(id, cobra);
		Parcelas.cambiar(id, c -> c.monedas += cobra);
		Mercado.asentar(j);
		sonar(j, 1.2F);
		String quien = j.getGameProfile().name();
		Buzon.dejar(p.dueno, "mercado", quien + " ha traído tu pedido", Formularios.enEspanol(nombre(p)) + " · Recógelo en la ciudad", "/mercado encargos");
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(p.dueno);
		if (otro != null) {
			Notificaciones.decir(otro, Notificaciones.Tipo.VENTAS, Texto.aviso("&e" + quien + " &fha traído tu pedido: &b").append(nombre(p)).append(Texto.de("&f. ")).append(Texto.boton("&e[Recogerlo]", "/mercado encargo " + numero, "&7En la ciudad")));
		}
		abrir(j, "&aPedido entregado: &e+¤" + Texto.numero(cobra) + "&a.");
	}

	private static void recoger(ServerPlayer j, int numero) {
		Pedido p = de(numero);
		if (!puede(j) || p == null || p.trae == null || !p.dueno.equals(j.getUUID())) {
			ver(j, numero, null);
			return;
		}
		ItemStack uno = new ItemStack(p.objeto());
		int monton = uno.getMaxStackSize(), huecos = (p.cuantos + monton - 1) / monton;
		long libres = Stream.iterate(0, n -> n < 36, n -> n + 1).filter(n -> j.getInventory().getItem(n).isEmpty()).count();
		if (libres < huecos) {
			ver(j, numero, "&cNecesitas " + huecos + (huecos == 1 ? " hueco libre" : " huecos libres") + " en el inventario.");
			return;
		}
		todos().remove(p);
		Parcelas.guardar();
		for (int quedan = p.cuantos; quedan > 0; quedan -= monton) {
			j.getInventory().add(uno.copyWithCount(Math.min(quedan, monton)));
		}
		Mercado.asentar(j);
		sonar(j, 1.1F);
		abrir(j, "&aPedido recogido.");
	}

	private static void cancelar(ServerPlayer j, int numero) {
		Pedido p = de(numero);
		if (!puede(j) || p == null || p.trae != null || !p.dueno.equals(j.getUUID())) {
			ver(j, numero, null);
			return;
		}
		devolver(p);
		abrir(j, "&aPedido retirado. &fHas recuperado &e¤" + Texto.numero(p.precio) + "&f.");
	}

	// ---- Las órdenes ----

	static LiteralArgumentBuilder<CommandSourceStack> ordenes(LiteralArgumentBuilder<CommandSourceStack> mercado) {
		var cual = IdentifierArgument.id();
		return mercado
			.then(literal("encargos").executes(c -> hacer(c, SeCompra::abrir)))
			.then(literal("pedir").executes(c -> hacer(c, SeCompra::elegir))
				.then(argument("que", cual).executes(c -> hacer(c, j -> cuanto(j, IdentifierArgument.getId(c, "que"), null)))))
			.then(literal("pedido").then(argument("que", cual).executes(c -> hacer(c, j -> pedir(j, IdentifierArgument.getId(c, "que"), "")))
				.then(argument("datos", StringArgumentType.greedyString()).executes(c -> hacer(c, j -> pedir(j, IdentifierArgument.getId(c, "que"), StringArgumentType.getString(c, "datos")))))))
			.then(numerado("encargo", (j, n) -> ver(j, n, null)))
			.then(numerado("entregar", SeCompra::entregar))
			.then(numerado("recoger", SeCompra::recoger))
			.then(numerado("cancelar", SeCompra::cancelar));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> numerado(String nombre, ObjIntConsumer<ServerPlayer> que) {
		return literal(nombre).then(argument("numero", IntegerArgumentType.integer(1)).executes(c -> hacer(c, j -> que.accept(j, IntegerArgumentType.getInteger(c, "numero")))));
	}

	private static int hacer(CommandContext<CommandSourceStack> c, Consumer<ServerPlayer> que) throws CommandSyntaxException {
		ServerPlayer j = c.getSource().getPlayerOrException();
		if (!Sesion.iniciada(j) || Juegos.juega(j)) {
			return 0;
		}
		if (!Proteccion.ciudad(j)) {
			j.sendSystemMessage(Texto.aviso("&cLos pedidos se entregan y se recogen en la ciudad. ").append(Texto.boton("&e[Ir a la ciudad]", "/ciudad", "&7Espera cinco segundos sin moverte")));
			return 0;
		}
		que.accept(j);
		return 1;
	}
}
