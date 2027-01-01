package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import eu.pb4.polymer.core.api.item.PolymerItem;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.red.MochilaClic;
import gg.calvos.craft.red.MochilaPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Una mochila para llevar más cosas encima. Es un objeto, y lo que guarda va dentro de él: esté donde esté (el inventario, un cofre, una tumba o el suelo), va con ella.
 * Cada cambio en la ventana se escribe en el objeto al momento, y la ventana solo vale mientras ese mismo objeto siga en su sitio: así nada se pierde ni se duplica.
 * La que se lleva puesta ocupa {@link #PUESTA}, un hueco que Minecraft ya guarda con el inventario y que los jugadores no usan: la muerte, las tumbas, los juegos y el modo creativo de las parcelas la tratan como lo demás.
 * Los dibujos salen de herramientas/generar_mochilas.py y generar_menu_mochila.py.
 */
public final class Mochila extends Item implements PolymerItem {
	/** Lo que cabe en cada tamaño y lo que cuesta llegar a él desde el anterior. */
	static final int[] HUECOS = {9, 18, 27}, PRECIOS = {150, 600, 1500};
	/** Lo que cuesta que recoja del suelo. */
	static final int MEJORA = 900;
	/** El hueco del inventario de la que se lleva a la espalda. */
	static final int PUESTA = Inventory.SLOT_BODY_ARMOR;
	static final List<String> TALLAS = List.of("pequeña", "mediana", "grande");
	/** Por el nombre de su modelo, y cómo se llama cada uno. */
	static final Map<String, String> ESTILOS = new LinkedHashMap<>();
	/** El color de cada tela, y el del juego que más se le parece, para quien no ve los dibujos. */
	static final Map<String, Integer> COLORES = new LinkedHashMap<>();
	static final Map<String, DyeColor> TINTES = Map.ofEntries(
		Map.entry("oliva", DyeColor.GREEN), Map.entry("verde", DyeColor.LIME), Map.entry("turquesa", DyeColor.CYAN), Map.entry("azul", DyeColor.BLUE), Map.entry("morado", DyeColor.PURPLE), Map.entry("rosa", DyeColor.PINK),
		Map.entry("rojo", DyeColor.RED), Map.entry("naranja", DyeColor.ORANGE), Map.entry("amarillo", DyeColor.YELLOW), Map.entry("blanco", DyeColor.WHITE), Map.entry("gris", DyeColor.GRAY), Map.entry("negro", DyeColor.BLACK)
	);
	/** Lo que mide de alto cada una, sin lo que lleva atado: ver herramientas/generar_mochilas.py. */
	private static final Map<String, float[]> ALTOS = Map.of("explorador", new float[] {7.4F, 9.4F, 11}, "montana", new float[] {8, 10, 12}, "mercader", new float[] {7.2F, 9, 10.6F});
	private static final String DATO = "calvoscraft_mochila";
	/** Cuántas líneas de lo que lleva dentro se leen al pasar el ratón. */
	private static final int LINEAS = 5;
	private static final Lamina LAMINA = new Lamina("menu_mochila.json", "mochila");
	private static Mochila mochila;
	/** Las que se abren con un clic en el inventario, al acabar ese clic. */
	private static final Map<UUID, ItemStack> POR_ABRIR = new LinkedHashMap<>();
	/** Lo último que se le ha contado a cada uno con el modpack. */
	private static final Map<UUID, Enviado> ENVIADO = new HashMap<>();

	private record Enviado(boolean puede, ItemStack mochila, Object dentro, Object datos, Object nombre) {
		boolean igual(Enviado o) {
			return o != null && this.puede == o.puede && this.mochila == o.mochila && this.dentro == o.dentro && this.datos == o.datos && this.nombre == o.nombre;
		}
	}

	static {
		ESTILOS.put("explorador", "Explorador");
		ESTILOS.put("montana", "Montaña");
		ESTILOS.put("mercader", "Mercader");
		JsonObject colores = Boceto.json("mochilas.json");
		colores.entrySet().forEach(e -> COLORES.put(e.getKey(), Integer.parseInt(e.getValue().getAsString().substring(1), 16)));
	}

	/** Cómo es: su estilo, su tamaño (de 0 a 2) y su color. */
	record Aspecto(String estilo, int talla, String color) {
		int huecos() {
			return HUECOS[this.talla];
		}

		/** El de su modelo, sin el color. */
		String modelo() {
			return "mochila/" + this.estilo + "_" + this.talla;
		}

		int tela() {
			return COLORES.get(this.color);
		}

		/** Cuánto queda su centro por debajo de los hombros de quien la lleva, en puntos de su dibujo: por arriba asoma un poco. */
		float baja() {
			return 1 + ALTOS.get(this.estilo)[this.talla] / 2;
		}

		Aspecto con(int talla) {
			return new Aspecto(this.estilo, talla, this.color);
		}
	}

	private Mochila(Properties p) {
		super(p);
	}

	public static void registrar() {
		ResourceKey<Item> clave = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "mochila"));
		mochila = Registry.register(BuiltInRegistries.ITEM, clave, new Mochila(new Properties().setId(clave).stacksTo(1).fireResistant()));
		PayloadTypeRegistry.clientboundPlay().register(MochilaPayload.TYPE, MochilaPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MochilaClic.TYPE, MochilaClic.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(MochilaClic.TYPE, (c, ctx) -> ctx.server().execute(() -> pulsar(ctx.player(), c)));
	}

	static ItemStack crear(Aspecto a) {
		ItemStack i = new ItemStack(mochila);
		vestir(i, a);
		return i;
	}

	private static void vestir(ItemStack i, Aspecto a) {
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> {
			CompoundTag d = t.getCompoundOrEmpty(DATO).copy();
			d.putString("estilo", a.estilo);
			d.putInt("talla", a.talla);
			d.putString("color", a.color);
			t.put(DATO, d);
		});
		// Hay menús que leen el nombre del objeto sin preguntarle a él.
		i.set(DataComponents.ITEM_NAME, nombre(a));
	}

	public static boolean es(ItemStack i) {
		return i.getItem() instanceof Mochila;
	}

	/** Una sin datos, como la que da un administrador con una orden, es la más sencilla. */
	static Aspecto aspecto(ItemStack i) {
		CompoundTag d = i.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompoundOrEmpty(DATO);
		String estilo = d.getStringOr("estilo", ""), color = d.getStringOr("color", "");
		return new Aspecto(ESTILOS.containsKey(estilo) ? estilo : "explorador", Math.clamp(d.getIntOr("talla", 0), 0, HUECOS.length - 1), COLORES.containsKey(color) ? color : "oliva");
	}

	static String nombreDe(int tela) {
		return COLORES.entrySet().stream().filter(e -> e.getValue() == tela).map(Map.Entry::getKey).findFirst().orElse("oliva");
	}

	/** La que lleva a la espalda, o vacío. */
	static ItemStack puesta(ServerPlayer j) {
		ItemStack i = j.getInventory().getItem(PUESTA);
		return es(i) ? i : ItemStack.EMPTY;
	}

	/** Si recoge del suelo: 0, no tiene la mejora; 1, la tiene en pausa; 2, activa. */
	static int recoge(ItemStack i) {
		return i.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompoundOrEmpty(DATO).getIntOr("recoge", 0);
	}

	static void recoge(ItemStack i, int v) {
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> {
			CompoundTag d = t.getCompoundOrEmpty(DATO).copy();
			d.putInt("recoge", v);
			t.put(DATO, d);
		});
	}

	private static List<ItemStack> dentro(ItemStack i) {
		return i.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().toList();
	}

	/** Le saca lo que lleva dentro y lo entrega. */
	static void vaciar(ItemStack i, Consumer<ItemStack> a) {
		List<ItemStack> cosas = dentro(i);
		i.remove(DataComponents.CONTAINER);
		cosas.forEach(a);
	}

	/** Pasa lo que lleva dentro a ese inventario. Lo que no quepa se queda en ella. */
	static void pasar(ItemStack i, Inventory a) {
		List<ItemStack> cosas = dentro(i);
		cosas.forEach(a::add);
		cosas = cosas.stream().filter(x -> !x.isEmpty()).toList();
		if (cosas.isEmpty()) {
			i.remove(DataComponents.CONTAINER);
		} else {
			i.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(cosas));
		}
	}

	/** El hueco del inventario en el que está justo ese objeto, o -1. */
	private static int hueco(ServerPlayer j, ItemStack i) {
		return IntStream.range(0, j.getInventory().getContainerSize()).filter(n -> j.getInventory().getItem(n) == i).findFirst().orElse(-1);
	}

	/** La que tiene en la mano; si no, la que lleva puesta; y si no, la primera. */
	private static ItemStack suya(ServerPlayer j) {
		Inventory i = j.getInventory();
		return Stream.concat(Stream.of(j.getMainHandItem(), i.getItem(PUESTA)), IntStream.range(0, i.getContainerSize()).mapToObj(i::getItem)).filter(Mochila::es).findFirst().orElse(ItemStack.EMPTY);
	}

	// --- Cómo se ve ---------------------------------------------------------------------------------------

	@Override
	public Component getName(ItemStack i) {
		return nombre(aspecto(i));
	}

	private static Component nombre(Aspecto a) {
		return Component.literal("Mochila " + TALLAS.get(a.talla));
	}

	@Override
	public Item getPolymerItem(ItemStack i, PacketContext quien) {
		return Items.PAPER;
	}

	/** En Bedrock cada color es un objeto distinto (herramientas/generar_bedrock.py); sin los dibujos del servidor, un saco de Minecraft de un color parecido. */
	@Override
	public Identifier getPolymerItemModel(ItemStack i, PacketContext quien, HolderLookup.Provider registros) {
		Aspecto a = aspecto(i);
		if (bedrock(quien)) {
			return enBedrock(i);
		}
		return PaqueteRecursos.tiene(quien) ? Identifier.fromNamespaceAndPath(CalvosCraft.ID, a.modelo()) : saco(a);
	}

	static Identifier enBedrock(ItemStack i) {
		Aspecto a = aspecto(i);
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, a.modelo() + "_" + a.color);
	}

	private static boolean bedrock(PacketContext quien) {
		GameProfile perfil = quien.get(PacketContext.GAME_PROFILE);
		return perfil != null && Bedrock.es(quien);
	}

	@Override
	public void modifyBasePolymerItemStack(ItemStack ve, ItemStack i, PacketContext quien, HolderLookup.Provider registros) {
		Aspecto a = aspecto(i);
		List<ItemStack> lleva = dentro(i);
		List<Component> l = new ArrayList<>();
		l.add(Botonera.linea("&7" + ESTILOS.get(a.estilo) + " · " + a.huecos() + " huecos"));
		if (recoge(i) > 0) {
			l.add(Botonera.linea(recoge(i) == 2 ? "&aRecoge objetos del suelo" : "&7Recoger objetos: en pausa"));
		}
		for (ItemStack q : lleva.subList(0, Math.min(LINEAS, lleva.size()))) {
			l.add(Component.empty().withStyle(s -> s.withItalic(false).withColor(0xDFE6F5)).append(q.getHoverName()).append(q.getCount() > 1 ? " ×" + q.getCount() : ""));
		}
		if (lleva.size() > LINEAS) {
			int mas = lleva.size() - LINEAS;
			l.add(Botonera.linea("&7y " + mas + (mas == 1 ? " objeto más" : " objetos más")));
		} else if (lleva.isEmpty()) {
			l.add(Botonera.linea("&7Está vacía"));
		}
		l.add(Botonera.linea(bedrock(quien) ? "&eUsa la mochila para abrirla" : "&eClic derecho para abrirla"));
		ve.set(DataComponents.ITEM_NAME, this.getName(i));
		ve.set(DataComponents.LORE, new ItemLore(l));
		// Lo que lleva ya se lee en las líneas de arriba.
		ve.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.CONTAINER, true));
		ve.set(DataComponents.CUSTOM_MODEL_DATA, tinte(a.tela()));
	}

	/** La de un escaparate: se ve igual, pero sin decir cómo se abre. */
	static ItemStack expuesta(ItemStack i, Aspecto a, boolean dibujada) {
		if (!es(i)) {
			i.set(DataComponents.ITEM_MODEL, dibujada ? Identifier.fromNamespaceAndPath(CalvosCraft.ID, a.modelo()) : saco(a));
			i.set(DataComponents.CUSTOM_MODEL_DATA, tinte(a.tela()));
		}
		return i;
	}

	private static Identifier saco(Aspecto a) {
		return Identifier.withDefaultNamespace(TINTES.get(a.color).getName() + "_bundle");
	}

	static CustomModelData tinte(int color) {
		return new CustomModelData(List.of(), List.of(), List.of(), List.of(0xFF000000 | color));
	}

	// --- Lo que no puede pasar ----------------------------------------------------------------------------

	/** Ni dentro de otra mochila, ni en una caja de shulker, ni en un saco. */
	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	/** Si se destruye en el suelo, lo que llevaba queda ahí, como con una caja de shulker. */
	@Override
	public void onDestroyed(ItemEntity e) {
		List<ItemStack> lleva = dentro(e.getItem());
		e.getItem().remove(DataComponents.CONTAINER);
		ItemUtils.onContainerDestroyed(e, lleva.stream());
	}

	// --- Abrirla ------------------------------------------------------------------------------------------

	@Override
	public InteractionResult use(Level nivel, Player quien, InteractionHand mano) {
		if (quien instanceof ServerPlayer j) {
			abrir(j, j.getItemInHand(mano));
		}
		return InteractionResult.CONSUME;
	}

	/** Clic derecho sobre ella en el inventario. */
	@Override
	public boolean overrideOtherStackedOnMe(ItemStack yo, ItemStack encima, Slot s, ClickAction clic, Player quien, SlotAccess cursor) {
		if (clic != ClickAction.SECONDARY || !encima.isEmpty() || !(quien instanceof ServerPlayer j) || s.container != j.getInventory() || j.containerMenu != j.inventoryMenu) {
			return false;
		}
		POR_ABRIR.put(j.getUUID(), yo);
		return true;
	}

	public static void tick(MinecraftServer s) {
		if (!POR_ABRIR.isEmpty()) {
			Map<UUID, ItemStack> ahora = Map.copyOf(POR_ABRIR);
			POR_ABRIR.clear();
			ahora.forEach((id, i) -> {
				ServerPlayer j = s.getPlayerList().getPlayer(id);
				if (j != null && j.containerMenu == j.inventoryMenu) {
					abrir(j, i);
				}
			});
		}
		s.getPlayerList().getPlayers().forEach(Mochila::contar);
	}

	/** Al modpack, lo que lleva dentro la puesta, si ha cambiado algo. */
	private static void contar(ServerPlayer j) {
		if (!ServerPlayNetworking.canSend(j, MochilaPayload.TYPE)) {
			return;
		}
		ItemStack i = puesta(j);
		Enviado e = new Enviado(puede(j), i, i.get(DataComponents.CONTAINER), i.get(DataComponents.CUSTOM_DATA), i.get(DataComponents.CUSTOM_NAME));
		if (e.igual(ENVIADO.get(j.getUUID()))) {
			return;
		}
		ENVIADO.put(j.getUUID(), e);
		List<ItemStack> dentro = i.isEmpty() ? List.of() : new Hoja(j, i, PUESTA).lista();
		ServerPlayNetworking.send(j, e.puede ? new MochilaPayload(true, i.copy(), dentro, i.isEmpty() ? 0 : aspecto(i).tela(), recoge(i)) : MochilaPayload.NADA);
	}

	public static void salir(UUID id) {
		ENVIADO.remove(id);
		POR_ABRIR.remove(id);
	}

	// --- Puesta -------------------------------------------------------------------------------------------

	/** Se la pone a la espalda; la que llevara pasa a ese hueco. */
	private static void poner(ServerPlayer j, int hueco) {
		Inventory i = j.getInventory();
		ItemStack nueva = i.getItem(hueco), antes = i.getItem(PUESTA);
		i.setItem(hueco, antes);
		i.setItem(PUESTA, nueva);
		sonar(j);
	}

	/** @return si había sitio en el inventario */
	private static boolean quitar(ServerPlayer j) {
		Inventory i = j.getInventory();
		int libre = i.getFreeSlot();
		if (libre < 0) {
			j.sendSystemMessage(Texto.de("&c" + Compras.LLENO), true);
			return false;
		}
		ItemStack antes = i.getItem(PUESTA);
		i.setItem(PUESTA, ItemStack.EMPTY);
		i.setItem(libre, antes);
		sonar(j);
		return true;
	}

	/** Recién comprada: si no lleva otra, a la espalda. @return si ha cabido */
	static boolean estrenar(ServerPlayer j, ItemStack nueva) {
		if (j.getInventory().getItem(PUESTA).isEmpty()) {
			j.getInventory().setItem(PUESTA, nueva);
			return true;
		}
		return j.getInventory().add(nueva);
	}

	private static void sonar(ServerPlayer j) {
		j.level().playSound(null, j.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8F, 1);
	}

	/** Un clic en el panel que acompaña al inventario en el modpack. Se decide con lo que hay ahora, no con lo que se veía al pulsar. */
	private static void pulsar(ServerPlayer j, MochilaClic c) {
		if (j.containerMenu != j.inventoryMenu || !puede(j) || j.hasInfiniteMaterials()) {
			return;
		}
		ItemStack de = puesta(j), lleva = j.inventoryMenu.getCarried();
		if (c.donde() == MochilaClic.ESPALDA) {
			if (es(lleva) || lleva.isEmpty() && !de.isEmpty() && !c.derecho() && !c.mayusculas()) {
				j.getInventory().setItem(PUESTA, lleva);
				j.inventoryMenu.setCarried(de);
				sonar(j);
			} else if (lleva.isEmpty() && !de.isEmpty()) {
				if (c.derecho()) {
					abrir(j, de);
				} else {
					quitar(j);
				}
			}
		} else if (!de.isEmpty()) {
			Hoja h = new Hoja(j, de, PUESTA);
			switch (c.donde()) {
				case MochilaClic.ORDENAR -> h.ordenar();
				case MochilaClic.REPETIDOS -> h.repetidos();
				case MochilaClic.RECOGER -> alternar(j, de);
				default -> h.pulsar(c.donde(), c.derecho(), c.mayusculas());
			}
		}
		j.inventoryMenu.broadcastChanges();
		contar(j);
	}

	private static void alternar(ServerPlayer j, ItemStack i) {
		int v = recoge(i);
		if (v > 0) {
			recoge(i, 3 - v);
			j.sendSystemMessage(Texto.de(v == 1 ? "&aLo que recojas irá a la mochila" : "&fLo que recojas irá al inventario"), true);
		}
	}

	/** Lo que toca del suelo, si la puesta tiene la mejora activa. Quita de ese montón lo que se guarda. @return si ha guardado algo */
	public static boolean recoger(ServerPlayer j, ItemStack que) {
		ItemStack de = puesta(j);
		if (de.isEmpty() || recoge(de) != 2 || !admite(que) || !puede(j) || j.hasInfiniteMaterials()) {
			return false;
		}
		// Con su ventana abierta hay que guardarlo en ella: si no, al cambiar algo allí se perdería.
		Hoja h = j.containerMenu instanceof Ventana v && v.hoja.de == de ? v.hoja : new Hoja(j, de, PUESTA);
		int antes = que.getCount();
		h.meter(que);
		return que.getCount() != antes;
	}

	private static boolean admite(ItemStack que) {
		return que.getItem().canFitInsideContainerItems() && !ObjetoBase.es(que) && !Propio.es(que);
	}

	/** El comando /mochila. */
	static boolean lleva(ServerPlayer j) {
		return !suya(j).isEmpty();
	}

	static void abrir(ServerPlayer j) {
		ItemStack i = suya(j);
		if (Obra.impide(j)) {
			return;
		}
		if (i.isEmpty()) {
			Personales.Perdida q = Personales.mochilas(j).stream().findFirst().orElse(null);
			j.sendSystemMessage(Texto.aviso(q == null ? "&fNo llevas ninguna mochila. La abuela Pura las vende en la Sastrería. " : q.tumba() != null ? "&fTu mochila está en tu tumba. " : "&fHas perdido tu mochila. Recupérala en la Sastrería por ¤" + q.precio() + ". ").append(Texto.boton("&e[Ir a la Sastrería]", "/sastreria", "&7Una flecha te guía hasta allí")));
			return;
		}
		abrir(j, i);
	}

	private static boolean puede(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && Sesion.iniciada(j) && !Obra.activa(j) && !Juegos.juega(j) && !Combate.enCombate(j);
	}

	private static void abrir(ServerPlayer j, ItemStack i) {
		if (Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.de("&cEstás en combate: no puedes abrir la mochila"), true);
			return;
		}
		int hueco = hueco(j, i);
		if (!es(i) || hueco < 0 || !puede(j)) {
			return;
		}
		Hoja h = new Hoja(j, i, hueco);
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> new Ventana(id, inventario, h), Ventana.titulo(h)));
		j.level().playSound(null, j.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.7F, 0.9F);
	}

	// --- Ampliarla ----------------------------------------------------------------------------------------

	/** La suya, si se puede ampliar. */
	static ItemStack ampliable(ServerPlayer j) {
		ItemStack i = suya(j);
		return aspecto(i).talla < HUECOS.length - 1 ? i : ItemStack.EMPTY;
	}

	/** La suya, si aún no recoge del suelo. */
	static ItemStack mejorable(ServerPlayer j) {
		ItemStack i = suya(j);
		return recoge(i) == 0 ? i : ItemStack.EMPTY;
	}

	/** Conserva lo que lleva dentro, su nombre, su estilo y su color. */
	static void ampliar(ItemStack i) {
		Aspecto a = aspecto(i);
		vestir(i, a.con(a.talla + 1));
	}

	// --- La ventana ---------------------------------------------------------------------------------------

	/** Lo que lleva dentro y, debajo, una fila de botones. */
	private static final class Hoja extends SimpleContainer {
		private final ServerPlayer jugador;
		private final ItemStack de;
		private final int hueco;
		private final Aspecto aspecto;
		private boolean lista;

		Hoja(ServerPlayer j, ItemStack de, int hueco) {
			super(Botonera.filasDeCofre(j, HUECOS[aspecto(de).talla]) * 9);
			this.jugador = j;
			this.de = de;
			this.hueco = hueco;
			this.aspecto = aspecto(de);
			List<ItemStack> todo = de.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).itemCopies().toList();
			for (int n = 0; n < Math.min(todo.size(), this.cabe()); n++) {
				this.setItem(n, todo.get(n));
			}
			this.lista = true;
		}

		int cabe() {
			return this.aspecto.huecos();
		}

		/** Si el objeto sigue siendo el mismo y en el mismo sitio. Al soltarlo, en el hueco queda el mismo objeto, pero vacío. */
		boolean vale() {
			return !this.de.isEmpty() && this.jugador.getInventory().getItem(this.hueco) == this.de && puede(this.jugador);
		}

		@Override
		public void setChanged() {
			super.setChanged();
			if (this.lista) {
				this.guardar();
			}
		}

		List<ItemStack> lista() {
			return IntStream.range(0, this.cabe()).mapToObj(this::getItem).toList();
		}

		/** Primero con lo que es igual y luego en los huecos libres. A ese montón le queda lo que no quepa. */
		void meter(ItemStack que) {
			this.lista = false;
			for (int vuelta = 0; vuelta < 2; vuelta++) {
				for (int n = 0; n < this.cabe() && !que.isEmpty(); n++) {
					ItemStack q = this.getItem(n);
					if (vuelta == 0 && !q.isEmpty() && ItemStack.isSameItemSameComponents(q, que)) {
						int pasa = Math.min(que.getCount(), q.getMaxStackSize() - q.getCount());
						if (pasa > 0) {
							q.grow(pasa);
							que.shrink(pasa);
						}
					} else if (vuelta == 1 && q.isEmpty()) {
						this.setItem(n, que.split(que.getMaxStackSize()));
					}
				}
			}
			this.lista = true;
			this.setChanged();
		}

		/** Mete del inventario, sin tocar la barra, lo que ya tenga igual dentro. */
		void repetidos() {
			Inventory i = this.jugador.getInventory();
			for (int n = Inventory.getSelectionSize(); n < Inventory.INVENTORY_SIZE; n++) {
				ItemStack que = i.getItem(n);
				if (!que.isEmpty() && n != this.hueco && admite(que) && this.lista().stream().anyMatch(q -> ItemStack.isSameItemSameComponents(q, que))) {
					this.meter(que);
					i.setItem(n, que.isEmpty() ? ItemStack.EMPTY : que);
				}
			}
		}

		/** Un clic en uno de sus huecos desde el inventario, con las mismas reglas que un cofre. */
		void pulsar(int n, boolean derecho, boolean mayusculas) {
			if (n < 0 || n >= this.cabe()) {
				return;
			}
			var menu = this.jugador.inventoryMenu;
			ItemStack hay = this.getItem(n), lleva = menu.getCarried();
			if (mayusculas) {
				if (!hay.isEmpty()) {
					this.jugador.getInventory().add(hay);
					this.setItem(n, hay.isEmpty() ? ItemStack.EMPTY : hay);
				}
			} else if (lleva.isEmpty()) {
				if (!hay.isEmpty()) {
					menu.setCarried(hay.split(derecho ? (hay.getCount() + 1) / 2 : hay.getCount()));
					this.setItem(n, hay.isEmpty() ? ItemStack.EMPTY : hay);
				}
			} else if (!admite(lleva)) {
				if (ObjetoBase.es(lleva)) {
					ObjetoBase.avisar(this.jugador);
				} else if (Propio.es(lleva)) {
					Propio.avisar(this.jugador);
				}
			} else if (hay.isEmpty()) {
				this.setItem(n, lleva.split(derecho ? 1 : lleva.getMaxStackSize()));
				menu.setCarried(lleva.isEmpty() ? ItemStack.EMPTY : lleva);
			} else if (ItemStack.isSameItemSameComponents(hay, lleva)) {
				int pasa = Math.min(derecho ? 1 : lleva.getCount(), hay.getMaxStackSize() - hay.getCount());
				if (pasa > 0) {
					hay.grow(pasa);
					lleva.shrink(pasa);
					menu.setCarried(lleva.isEmpty() ? ItemStack.EMPTY : lleva);
					this.setChanged();
				}
			} else if (lleva.getCount() <= lleva.getMaxStackSize()) {
				this.setItem(n, lleva);
				menu.setCarried(hay);
			}
		}

		void guardar() {
			List<ItemStack> l = this.lista();
			if (l.stream().allMatch(ItemStack::isEmpty)) {
				this.de.remove(DataComponents.CONTAINER);
			} else {
				this.de.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(l));
			}
		}

		@Override
		public boolean stillValid(Player j) {
			return this.vale();
		}

		/** Junta los montones iguales y los pone por orden: primero los bloques, y dentro de cada clase, por su nombre. */
		void ordenar() {
			List<ItemStack> l = new ArrayList<>();
			for (int n = 0; n < this.cabe(); n++) {
				ItemStack i = this.getItem(n).copy();
				for (ItemStack q : l) {
					if (!i.isEmpty() && ItemStack.isSameItemSameComponents(q, i)) {
						int pasa = Math.min(i.getCount(), q.getMaxStackSize() - q.getCount());
						q.grow(pasa);
						i.shrink(pasa);
					}
				}
				if (!i.isEmpty()) {
					l.add(i);
				}
			}
			l.sort(Comparator.comparing((ItemStack i) -> !(i.getItem() instanceof net.minecraft.world.item.BlockItem)).thenComparing(i -> BuiltInRegistries.ITEM.getKey(i.getItem()).toString()).thenComparing(i -> -i.getCount()));
			this.lista = false;
			for (int n = 0; n < this.cabe(); n++) {
				this.setItem(n, n < l.size() ? l.get(n) : ItemStack.EMPTY);
			}
			this.lista = true;
			this.setChanged();
		}
	}

	private static final class Ventana extends ChestMenu {
		private final Hoja hoja;
		private final boolean dibujado;

		Ventana(int id, Inventory inventario, Hoja h) {
			super(Botonera.cofre(h.getContainerSize() / 9), id, inventario, h, h.getContainerSize() / 9);
			this.hoja = h;
			this.dibujado = dibujado(h.jugador);
			for (int i = 0; i < h.cabe(); i++) {
				Slot antes = this.slots.get(i);
				Slot s = new Slot(h, i, antes.x, antes.y) {
					@Override
					public boolean mayPlace(ItemStack que) {
						return admite(que);
					}
				};
				s.index = i;
				this.slots.set(i, s);
			}
			this.botones();
		}

		private static boolean dibujado(ServerPlayer j) {
			return PaqueteRecursos.tiene(j) && !Formularios.usa(j);
		}

		static Component titulo(Hoja h) {
			Aspecto a = h.aspecto;
			String nombre = h.de.has(DataComponents.CUSTOM_NAME) ? h.de.getHoverName().getString() : "Mochila " + TALLAS.get(a.talla);
			if (!dibujado(h.jugador)) {
				// En Bedrock, el paquete reconoce la mochila por su frase: herramientas/generar_contenedores_bedrock.py.
				return Texto.de(Formularios.usa(h.jugador) ? "&f" + nombre + "\n&f" + a.huecos() + " huecos para llevar contigo" : "&0" + nombre + " &8· " + a.huecos() + " huecos");
			}
			var capas = LAMINA.datos.getAsJsonObject("figuras").getAsJsonArray(a.estilo).get(a.talla).getAsJsonArray();
			MutableComponent t = Component.empty()
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("fondos").get(a.talla).getAsString(), claro(a.tela())))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("frentes").get(a.talla).getAsString()))
				.append(LAMINA.pieza(capas.get(0).getAsString())).append(LAMINA.pieza(capas.get(1).getAsString(), a.tela()));
			while (LAMINA.ancho(nombre, 10) > 128) {
				nombre = nombre.substring(0, nombre.length() - 2).strip() + "…";
			}
			return t.append(LAMINA.escribir("mochila_nombre", 10, 36, nombre, 0xF4F7FF))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("placas").get(a.talla).getAsJsonArray().get(Math.min(1, recoge(h.de))).getAsString(), Pie.claro(a.tela())))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("pies").get(a.talla).getAsJsonArray().get((h.hueco == PUESTA ? 3 : 0) + recoge(h.de)).getAsString()))
				.append(LAMINA.escribir("mochila_cuenta", 6.4, 36, a.huecos() + " huecos para llevar contigo", 0xE6EAF2));
		}

		/** El color de la tela con más luz: el fondo ya trae la suya. */
		private static int claro(int c) {
			int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, m = Math.max(r, Math.max(g, b));
			double k = (0.6 + 0.4 * m / 255) * 255 / m;
			return (int) (r * k) << 16 | (int) (g * k) << 8 | (int) (b * k);
		}

		private void botones() {
			int pie = this.hoja.cabe();
			ItemStack ordenar = Botonera.icono(Items.BOOK, "&eOrdenar", "&7Junta lo que es igual y lo coloca por orden");
			ItemStack repetidos = Botonera.icono(Items.HOPPER, "&aGuardar repetidos", "&7Guarda lo que ya tenga iguales dentro", "&7No toca tu barra de objetos");
			int recoge = recoge(this.hoja.de);
			boolean puesta = this.hoja.hueco == PUESTA;
			ItemStack espalda = Botonera.icono(Items.LEATHER_CHESTPLATE, puesta ? "&eQuitártela" : "&aPonértela", puesta ? "&7Pasa a tu inventario" : "&7Va a la espalda y no ocupa un hueco");
			ItemStack suelo = Botonera.icono(recoge == 2 ? Items.DYE.pick(DyeColor.LIME) : Items.DYE.pick(DyeColor.GRAY), recoge == 2 ? "&aRecoger objetos: activado" : "&fRecoger objetos: en pausa", "&7Lo que recoges va a la mochila puesta");
			if (this.dibujado) {
				double y = 20.9 + 2 * pie;
				for (int c = 0; c < 9; c++) {
					int cual = this.cual(c);
					ItemStack i = Botonera.con((cual == 0 ? ordenar : cual == 1 ? repetidos : cual == 2 ? espalda : suelo).copy(), "nada");
					this.hoja.setItem(pie + c, switch (cual) {
						case 0 -> Botonera.marcar(i, pie, 5, y, 34, 13.4);
						case 1 -> Botonera.marcar(i, pie + 2, 41, y, 56, 13.4);
						case 2 -> Botonera.marcar(i, pie + 5, 99, y, recoge == 0 ? 72 : 35, 13.4);
						default -> Botonera.marcar(i, pie + 7, 136, y, 35, 13.4);
					});
				}
				return;
			}
			if (Formularios.usa(this.hoja.jugador)) { // Con nombres cortos: se leen dentro del botón.
				ordenar = Botonera.enCofre(Items.BOOK, "Ordenar", false);
				repetidos = Botonera.enCofre(Items.HOPPER, "Guardar repetidos", false);
				espalda = Botonera.enCofre(Items.LEATHER_CHESTPLATE, puesta ? "Quitártela" : "Ponértela", false);
				suelo = Botonera.enCofre(Items.DYE.pick(recoge == 2 ? DyeColor.LIME : DyeColor.GRAY), recoge == 2 ? "Recoger: activado" : "Recoger: en pausa", recoge == 2);
			}
			for (int c = 0; pie + c < this.hoja.getContainerSize(); c++) {
				ItemStack i = switch (this.cual(c)) {
					case 0 -> ordenar;
					case 1 -> repetidos;
					case 2 -> espalda;
					case 3 -> suelo;
					default -> Botonera.cerrada(this.hoja.jugador);
				};
				this.hoja.setItem(pie + c, i);
			}
		}

		/** Qué botón ocupa esa casilla del pie: ordenar, guardar repetidos, ponérsela o recoger; -1 si ninguno. */
		private int cual(int c) {
			if (!this.dibujado) {
				if (Formularios.usa(this.hoja.jugador)) {
					int k = this.hoja.cabe() + c - Botonera.plaza(this.hoja.getContainerSize(), 0);
					return k < 0 || k > 3 || k == 3 && recoge(this.hoja.de) == 0 ? -1 : k;
				}
				return c == 0 ? 0 : c == 2 ? 1 : c == 6 ? 2 : c == 8 && recoge(this.hoja.de) > 0 ? 3 : -1;
			}
			return c < 2 ? 0 : c < 5 ? 1 : c < 7 || recoge(this.hoja.de) == 0 ? 2 : 3;
		}

		private boolean boton(int hueco) {
			return hueco >= this.hoja.cabe() && hueco < this.hoja.getContainerSize();
		}

		/** Si ese clic movería la propia mochila: abierta, no se mueve de su sitio. */
		private boolean ella(int hueco, int raton, ContainerInput tipo) {
			Slot s = hueco >= 0 && hueco < this.slots.size() ? this.getSlot(hueco) : null;
			return s != null && s.container == this.hoja.jugador.getInventory() && s.getContainerSlot() == this.hoja.hueco || tipo == ContainerInput.SWAP && raton == this.hoja.hueco;
		}

		@Override
		public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
			if (!this.hoja.vale()) {
				return; // Se cierra sola en este mismo instante.
			}
			if (this.ella(hueco, raton, tipo)) {
				this.sendAllDataToRemote();
				return;
			}
			if (!this.boton(hueco)) {
				super.clicked(hueco, raton, tipo, quien);
				this.hoja.guardar();
				return;
			}
			if (tipo == ContainerInput.PICKUP && this.getCarried().isEmpty()) {
				ServerPlayer j = this.hoja.jugador;
				switch (this.cual(hueco - this.hoja.cabe())) {
					case 0 -> this.hoja.ordenar();
					case 1 -> this.hoja.repetidos();
					case 2 -> {
						if (this.hoja.hueco != PUESTA) {
							poner(j, this.hoja.hueco);
							this.otraVez();
						} else if (quitar(j)) {
							this.otraVez();
						}
						return;
					}
					case 3 -> {
						alternar(j, this.hoja.de);
						this.otraVez();
						return;
					}
					default -> {
					}
				}
			}
			this.sendAllDataToRemote();
		}

		/** Con el dibujo de sus botones al día. */
		private void otraVez() {
			this.hoja.jugador.closeContainer();
			abrir(this.hoja.jugador, this.hoja.de);
		}

		@Override
		public boolean canDragTo(Slot s) {
			return !this.boton(s.index);
		}

		@Override
		public boolean canTakeItemForPickAll(ItemStack que, Slot s) {
			return !this.boton(s.index);
		}

		@Override
		public ItemStack quickMoveStack(Player quien, int hueco) {
			Slot s = this.slots.get(hueco);
			if (this.boton(hueco) || !s.hasItem()) {
				return ItemStack.EMPTY;
			}
			ItemStack que = s.getItem();
			int cabe = this.hoja.cabe(), antes = que.getCount();
			boolean mueve = hueco < cabe ? this.moveItemStackTo(que, this.hoja.getContainerSize(), this.slots.size(), true) : this.moveItemStackTo(que, 0, cabe, false);
			if (mueve && que.getCount() != antes) {
				s.setByPlayer(que.isEmpty() ? ItemStack.EMPTY : que);
			}
			// Ya está todo movido: repetirlo no haría nada más.
			return ItemStack.EMPTY;
		}
	}
}
