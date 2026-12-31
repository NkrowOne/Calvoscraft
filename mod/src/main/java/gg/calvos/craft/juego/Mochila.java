package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import eu.pb4.polymer.core.api.item.PolymerItem;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Boceto;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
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
 * Los dibujos salen de herramientas/generar_mochilas.py y generar_menu_mochila.py.
 */
public final class Mochila extends Item implements PolymerItem {
	/** Lo que cabe en cada tamaño y lo que cuesta llegar a él desde el anterior. */
	static final int[] HUECOS = {9, 18, 27}, PRECIOS = {150, 600, 1500};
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
	}

	static ItemStack crear(Aspecto a) {
		ItemStack i = new ItemStack(mochila);
		vestir(i, a);
		return i;
	}

	private static void vestir(ItemStack i, Aspecto a) {
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> {
			CompoundTag d = new CompoundTag();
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

	private static List<ItemStack> dentro(ItemStack i) {
		return i.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().toList();
	}

	/** El hueco del inventario en el que está justo ese objeto, o -1. */
	private static int hueco(ServerPlayer j, ItemStack i) {
		return IntStream.range(0, j.getInventory().getContainerSize()).filter(n -> j.getInventory().getItem(n) == i).findFirst().orElse(-1);
	}

	/** La que tiene en la mano o, si no, la primera que lleve. */
	static ItemStack suya(ServerPlayer j) {
		if (es(j.getMainHandItem())) {
			return j.getMainHandItem();
		}
		Inventory i = j.getInventory();
		return IntStream.range(0, i.getContainerSize()).mapToObj(i::getItem).filter(Mochila::es).findFirst().orElse(ItemStack.EMPTY);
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
	}

	/** El comando /mochila. */
	static void abrir(ServerPlayer j) {
		ItemStack i = suya(j);
		if (Obra.impide(j)) {
			return;
		}
		if (i.isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&fNo llevas ninguna mochila. La abuela Pura las vende en su sastrería. ").append(Texto.boton("&e[Ir a la sastrería]", "/sastreria", "&7Te guía hasta la abuela Pura")));
			return;
		}
		abrir(j, i);
	}

	private static boolean puede(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && Sesion.iniciada(j) && !Obra.activa(j) && !Juegos.juega(j) && !Combate.enCombate(j);
	}

	private static void abrir(ServerPlayer j, ItemStack i) {
		if (Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.de("&cNo puedes abrir la mochila en combate"), true);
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

	/** La que se puede ampliar: la de la mano o, si no, la primera que no sea grande. Vacío si no hay ninguna. */
	static ItemStack ampliable(ServerPlayer j) {
		ItemStack mano = j.getMainHandItem();
		if (es(mano)) {
			return aspecto(mano).talla < HUECOS.length - 1 ? mano : ItemStack.EMPTY;
		}
		Inventory i = j.getInventory();
		return IntStream.range(0, i.getContainerSize()).mapToObj(i::getItem).filter(q -> es(q) && aspecto(q).talla < HUECOS.length - 1).findFirst().orElse(ItemStack.EMPTY);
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
			super(HUECOS[aspecto(de).talla] + 9);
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

		void guardar() {
			List<ItemStack> l = IntStream.range(0, this.cabe()).mapToObj(this::getItem).toList();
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
		private static final List<MenuType<ChestMenu>> TIPOS = List.of(MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4);
		private final Hoja hoja;
		private final boolean dibujado;

		Ventana(int id, Inventory inventario, Hoja h) {
			super(TIPOS.get(h.aspecto.talla), id, inventario, h, h.cabe() / 9 + 1);
			this.hoja = h;
			this.dibujado = dibujado(h.jugador);
			for (int i = 0; i < h.cabe(); i++) {
				Slot antes = this.slots.get(i);
				Slot s = new Slot(h, i, antes.x, antes.y) {
					@Override
					public boolean mayPlace(ItemStack que) {
						return que.getItem().canFitInsideContainerItems();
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
				return Texto.de("&0" + nombre + " &8· " + a.huecos() + " huecos");
			}
			var capas = LAMINA.datos.getAsJsonObject("figuras").getAsJsonArray(a.estilo).get(a.talla).getAsJsonArray();
			MutableComponent t = Component.empty()
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("fondos").get(a.talla).getAsString(), claro(a.tela())))
				.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("frentes").get(a.talla).getAsString()))
				.append(LAMINA.pieza(capas.get(0).getAsString())).append(LAMINA.pieza(capas.get(1).getAsString(), a.tela()));
			while (LAMINA.ancho(nombre, 10) > 128) {
				nombre = nombre.substring(0, nombre.length() - 2).strip() + "…";
			}
			return t.append(LAMINA.escribir("mochila_nombre", 10, 36, nombre, 0xF4F7FF)).append(LAMINA.escribir("mochila_cuenta", 6.4, 36, a.huecos() + " huecos para llevar contigo", 0xE6EAF2));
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
			if (this.dibujado) {
				double y = 19.4 + 2 * pie;
				for (int c = 0; c < 9; c++) {
					this.hoja.setItem(pie + c, c < 4 ? Botonera.marcar(Botonera.con(ordenar.copy(), "nada"), pie, 5, y, 73, 13.4) : Botonera.marcar(Botonera.con(repetidos.copy(), "nada"), pie + 4, 80, y, 91, 13.4));
				}
				return;
			}
			ItemStack nada = new ItemStack(Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY));
			nada.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
			for (int c = 0; c < 9; c++) {
				this.hoja.setItem(pie + c, c == 0 ? ordenar : c == 8 ? repetidos : nada.copy());
			}
		}

		private boolean boton(int hueco) {
			return hueco >= this.hoja.cabe() && hueco < this.hoja.cabe() + 9;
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
				int c = hueco - this.hoja.cabe();
				if (this.dibujado ? c < 4 : c == 0) {
					this.hoja.ordenar();
				} else if (this.dibujado || c == 8) {
					this.repetidos();
				}
			}
			this.sendAllDataToRemote();
		}

		private void repetidos() {
			Inventory i = this.hoja.jugador.getInventory();
			int cabe = this.hoja.cabe();
			for (int n = Inventory.getSelectionSize(); n < Inventory.INVENTORY_SIZE; n++) {
				ItemStack que = i.getItem(n);
				if (!que.isEmpty() && n != this.hoja.hueco && IntStream.range(0, cabe).anyMatch(k -> ItemStack.isSameItemSameComponents(this.hoja.getItem(k), que))) {
					this.moveItemStackTo(que, 0, cabe, false);
					i.setItem(n, que.isEmpty() ? ItemStack.EMPTY : que);
				}
			}
			this.hoja.setChanged();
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
			boolean mueve = hueco < cabe ? this.moveItemStackTo(que, cabe + 9, this.slots.size(), true) : this.moveItemStackTo(que, 0, cabe, false);
			if (mueve && que.getCount() != antes) {
				s.setByPlayer(que.isEmpty() ? ItemStack.EMPTY : que);
			}
			// Ya está todo movido: repetirlo no haría nada más.
			return ItemStack.EMPTY;
		}
	}
}
