package gg.calvos.craft.juego;

import eu.pb4.polymer.core.api.item.PolymerItem;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * El Centinela y las torretas sin colocar, en el inventario de su dueño. Solo enseñan lo que dice su cuenta ({@link Bases}): si falta alguno, vuelve;
 * si sobra, desaparece. Por eso no se pierden, no se duplican y uno ajeno no sirve de nada. No salen del inventario: ni se tiran ni se guardan ni caen al morir.
 */
public final class ObjetoBase extends Item implements PolymerItem {
	private static final int CADA = 10, MONTON = 16;
	private static final Map<PiezaBase.Cual, ObjetoBase> TODOS = new EnumMap<>(PiezaBase.Cual.class);
	/** A quién se le ha dicho ya que no le caben. */
	private static final Set<UUID> SIN_SITIO = new HashSet<>();

	/** Quien ha muerto con el Centinela encima, hasta que reaparece, y la última frase que leyó cada uno. */
	private static final Set<UUID> CAIDOS = new HashSet<>();
	private static final Map<UUID, Integer> ULTIMA = new HashMap<>();
	private static final List<String> FRASES = List.of(
		"Tu Centinela sigue a tu lado para protegerte… hasta después de la muerte.",
		"Ni la muerte os separa: tu Centinela sigue contigo.",
		"Has caído, pero tu Centinela no te abandona.",
		"Tu Centinela ha vuelto contigo del otro lado. No pregunta: solo protege.",
		"Tus objetos esperan en la tumba. Conservas tu Centinela.",
		"Fiel hasta el final, y después también: tu Centinela sigue contigo.",
		"Tu Centinela ha salido de esta mejor que tú. Sigue en tu inventario.",
		"Mueras donde mueras, tu Centinela vuelve contigo."
	);

	private final PiezaBase.Cual cual;

	private ObjetoBase(PiezaBase.Cual cual, Properties p) {
		super(p);
		this.cual = cual;
	}

	static void registrar() {
		for (PiezaBase.Cual c : PiezaBase.Cual.values()) {
			ResourceKey<Item> clave = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "base_" + c.getSerializedName()));
			boolean atril = c == PiezaBase.Cual.ATRIL;
			TODOS.put(c, Registry.register(BuiltInRegistries.ITEM, clave, new ObjetoBase(c, new Properties().setId(clave).stacksTo(MONTON)
				.component(DataComponents.LORE, new ItemLore(List.of(Texto.de(atril ? "&7Colócalo donde quieras proteger tu base" : "&7Colócala dentro de tu base protegida")))))));
		}
	}

	// --- Cómo se ve ---------------------------------------------------------------------------------------

	@Override
	public Component getName(ItemStack i) {
		return Component.literal(this.cual == PiezaBase.Cual.ATRIL ? "Centinela" : "Torreta");
	}

	@Override
	public void modifyBasePolymerItemStack(ItemStack ve, ItemStack i, PacketContext quien, HolderLookup.Provider registros) {
		ve.set(DataComponents.ITEM_NAME, this.getName(i));
	}

	@Override
	public Item getPolymerItem(ItemStack i, PacketContext quien) {
		return Items.PAPER;
	}

	@Override
	public Identifier getPolymerItemModel(ItemStack i, PacketContext quien, HolderLookup.Provider registros) {
		return Identifier.fromNamespaceAndPath(CalvosCraft.ID, "base/objeto_" + this.cual.getSerializedName());
	}

	// --- De quién es --------------------------------------------------------------------------------------

	/** También el instrumento que se prueba en la tienda: tampoco sale del inventario. */
	public static boolean es(ItemStack i) {
		return i.getItem() instanceof ObjetoBase || Prueba.es(i);
	}

	private static int sinColocar(ServerPlayer j, PiezaBase.Cual cual) {
		Bases.Dueno d = Bases.de(j.getUUID());
		return Math.min(MONTON, cual == PiezaBase.Cual.ATRIL ? d.atrilesGuardados() : d.torretasGuardadas());
	}

	/** Si lo que lleva encima es su inventario de supervivencia: mientras crea o juega lleva otro, que se borra al terminar. */
	private static boolean suInventario(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && Sesion.iniciada(j) && !Obra.activa(j) && !Juegos.juega(j);
	}

	/** La que tiene en la mano principal, o null. */
	static PiezaBase.Cual enMano(ServerPlayer j) {
		return j.getMainHandItem().getItem() instanceof ObjetoBase o && suInventario(j) ? o.cual : null;
	}

	static void tick(MinecraftServer s) {
		if (s.getTickCount() % CADA == 0) {
			s.getPlayerList().getPlayers().forEach(ObjetoBase::repasar);
		}
	}

	static void salir(UUID id) {
		SIN_SITIO.remove(id);
		CAIDOS.remove(id);
		ULTIMA.remove(id);
	}

	/** Deja en su inventario las que tiene sin colocar, ni una más ni una menos. */
	static void repasar(ServerPlayer j) {
		if (!suInventario(j)) {
			return;
		}
		boolean falta = false;
		for (ObjetoBase o : TODOS.values()) {
			falta |= !o.igualar(j, sinColocar(j, o.cual));
		}
		if (!falta) {
			SIN_SITIO.remove(j.getUUID());
		} else if (SIN_SITIO.add(j.getUUID())) {
			j.sendSystemMessage(Texto.aviso("&cTienes el inventario lleno. &fLibera un hueco para recibir los elementos de tu base sin colocar"));
		}
	}

	/** @return si ha cabido */
	private boolean igualar(ServerPlayer j, int debe) {
		Inventory i = j.getInventory();
		List<ItemStack> suyos = new ArrayList<>();
		if (i.getSelectedItem().is(this)) {
			suyos.add(i.getSelectedItem()); // Al colocar, se gasta el de la mano.
		}
		for (int n = 0; n < i.getContainerSize(); n++) {
			if (i.getItem(n).is(this) && i.getItem(n) != i.getSelectedItem()) {
				suyos.add(i.getItem(n));
			}
		}
		if (j.containerMenu.getCarried().is(this)) {
			suyos.add(j.containerMenu.getCarried());
		}
		int sobran = suyos.stream().mapToInt(ItemStack::getCount).sum() - debe;
		if (sobran == 0) {
			return true;
		}
		for (ItemStack s : suyos) {
			if (sobran > 0) {
				int quita = Math.min(sobran, s.getCount());
				s.shrink(quita);
				sobran -= quita;
			}
		}
		if (sobran < 0 && !suyos.isEmpty()) {
			suyos.getFirst().grow(-sobran); // Entre todos no pasan de un montón.
		} else if (sobran < 0) {
			int libre = i.getFreeSlot();
			if (libre < 0) {
				return false;
			}
			i.setItem(libre, new ItemStack(this, -sobran));
		}
		i.setChanged();
		return true;
	}

	/** Si puede recibir esas piezas. */
	static boolean cabe(ServerPlayer j, PiezaBase.Cual... cuales) {
		if (!suInventario(j)) {
			return true; // Las recibe al volver a su inventario.
		}
		int huecos = 0;
		for (PiezaBase.Cual c : cuales) {
			huecos += j.getInventory().contains(i -> i.is(TODOS.get(c))) ? 0 : 1;
		}
		return j.getInventory().getNonEquipmentItems().stream().filter(ItemStack::isEmpty).count() >= huecos;
	}

	/** Lo mismo, y si no puede, se lo dice. */
	static boolean hayHueco(ServerPlayer j, PiezaBase.Cual... cuales) {
		if (cabe(j, cuales)) {
			return true;
		}
		j.sendSystemMessage(Texto.aviso("&cTienes el inventario lleno. &fDeja un hueco libre para " + (cuales.length > 1 ? "el Centinela y las torretas" : cuales[0].el())));
		return false;
	}

	/** Se la pone en la mano para que elija el sitio. @return si la tiene */
	static boolean empunar(ServerPlayer j, PiezaBase.Cual cual) {
		repasar(j);
		Inventory i = j.getInventory();
		int hueco = -1;
		for (int n = Inventory.INVENTORY_SIZE - 1; n >= 0; n--) {
			hueco = i.getItem(n).is(TODOS.get(cual)) ? n : hueco;
		}
		if (!suInventario(j) || hueco < 0) {
			return false;
		}
		if (!Inventory.isHotbarSlot(hueco)) {
			ItemStack antes = i.getSelectedItem();
			i.setItem(i.getSelectedSlot(), i.getItem(hueco));
			i.setItem(hueco, antes);
		} else {
			i.setSelectedSlot(hueco);
			j.connection.send(new ClientboundSetHeldSlotPacket(hueco));
		}
		return true;
	}

	// --- No sale del inventario ---------------------------------------------------------------------------

	/** Ni a un cofre ni fuera de la ventana. */
	public static boolean impide(AbstractContainerMenu menu, int hueco, int boton, ContainerInput tipo, Player quien) {
		if (!(quien instanceof ServerPlayer j)) {
			return false;
		}
		Slot s = hueco >= 0 && hueco < menu.slots.size() ? menu.getSlot(hueco) : null;
		if (s != null && Prueba.es(s.getItem()) || Prueba.es(menu.getCarried()) || tipo == ContainerInput.SWAP && boton >= 0 && boton < j.getInventory().getContainerSize() && Prueba.es(j.getInventory().getItem(boton))) {
			avisar(j); // El de prueba no cambia ni de casilla.
			return true;
		}
		boolean suyo = s != null && s.container == j.getInventory(), lleva = es(menu.getCarried()), hay = s != null && es(s.getItem());
		boolean impide = switch (tipo) {
			case PICKUP -> lleva && !suyo;
			case QUICK_CRAFT -> lleva && s != null && !suyo;
			case QUICK_MOVE -> hay && !(menu instanceof InventoryMenu);
			case SWAP -> !suyo && boton >= 0 && boton < j.getInventory().getContainerSize() && es(j.getInventory().getItem(boton));
			case THROW -> hay;
			default -> false;
		};
		if (impide) {
			avisar(j);
		}
		return impide;
	}

	public static void avisar(ServerPlayer j) {
		j.sendSystemMessage(Texto.de(Prueba.activa(j) ? "&fNo puedes mover este instrumento mientras lo pruebas" : "&fNo puedes tirar ni guardar este objeto: colócalo en tu base"), true);
	}

	/** Al morir no van a la tumba: vuelven al reaparecer. */
	static void quitar(ServerPlayer j) {
		Inventory i = j.getInventory();
		for (int n = 0; n < i.getContainerSize(); n++) {
			if (es(i.getItem(n))) {
				if (i.getItem(n).is(TODOS.get(PiezaBase.Cual.ATRIL))) {
					CAIDOS.add(j.getUUID());
				}
				i.setItem(n, ItemStack.EMPTY);
			}
		}
	}

	/** Recién reaparecido: ya los lleva otra vez. Si murió con el Centinela encima, se lo recuerda con una frase distinta a la de la última vez. */
	public static void renacer(ServerPlayer j) {
		repasar(j);
		if (CAIDOS.remove(j.getUUID()) && j.getInventory().contains(i -> i.is(TODOS.get(PiezaBase.Cual.ATRIL)))) {
			int antes = ULTIMA.getOrDefault(j.getUUID(), -1), cual = j.getRandom().nextInt(FRASES.size() - (antes < 0 ? 0 : 1));
			cual += antes >= 0 && cual >= antes ? 1 : 0;
			ULTIMA.put(j.getUUID(), cual);
			j.sendSystemMessage(Texto.aviso("&b" + FRASES.get(cual)));
		}
	}

	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}
}
