package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.CreativeModeTabsAccessor;
import gg.calvos.craft.red.MuestrarioPayload;
import gg.calvos.craft.red.MuestrarioPayload.Grupo;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.impl.creativetab.FabricCreativeModeTabImpl;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;

/** Nuestra pestaña del modo creativo. Lo que lleva dentro lo envía el servidor (juego/Muestrario), por grupos: hasta entonces no se ve. */
public final class PestanasPropias {
	/** Los objetos que caben en una fila de la lista. */
	private static final int FILA = 9;
	private static CreativeModeTab nuestra;
	private static List<List<ItemStack>> llenas = List.of();
	/** De qué grupo es cada objeto de la lista que se ve. */
	private static final Map<ItemStack, Grupo> DE = new IdentityHashMap<>();

	private PestanasPropias() {
	}

	static void registrar() {
		nuestra = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "muestra"), FabricCreativeModeTab.builder().title(Component.literal("CalvosCraft")).icon(() -> icono("calvoscraft:launcher"))
			.displayItems((como, van) -> {
				Set<ItemStack> ya = ItemStackLinkedSet.createTypeAndComponentsSet();
				llenas.forEach(l -> l.stream().filter(ya::add).forEach(i -> van.accept(i.copy())));
			}).build());
		PayloadTypeRegistry.clientboundPlay().register(MuestrarioPayload.TYPE, MuestrarioPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(MuestrarioPayload.TYPE, (m, contexto) -> llenar(m.grupos()));
		CalvosCraftCliente.alSalir(() -> llenar(List.of()));
	}

	private static void llenar(List<List<ItemStack>> con) {
		llenas = con;
		CreativeModeTabsAccessor.calvoscraft$olvidar(null);
	}

	private static ItemStack icono(String cual) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(cual));
		return i;
	}

	public static boolean es(CreativeModeTab t) {
		return t == nuestra;
	}

	/** Fabric lleva a otra página las pestañas de los mods. Con nuestro marco hay sitio para la nuestra junto a las de Minecraft. */
	static void alFrente(boolean conMarco) {
		((FabricCreativeModeTabImpl) nuestra).fabric_setPage(conMarco ? 0 : 1);
	}

	/** Cada grupo empieza en una fila nueva, para que se distingan. */
	public static void repartir(CreativeModeInventoryScreen.ItemPickerMenu lista) {
		DE.clear();
		lista.items.clear();
		for (int g = 0; g < llenas.size(); g++) {
			while (lista.items.size() % FILA != 0) {
				lista.items.add(ItemStack.EMPTY);
			}
			for (ItemStack i : llenas.get(g)) {
				ItemStack copia = i.copy();
				DE.put(copia, Grupo.values()[g]);
				lista.items.add(copia);
			}
		}
		lista.scrollTo(0);
	}

	/** Cómo se llama el grupo de ese objeto de la lista, o null. */
	static String grupo(ItemStack i) {
		Grupo g = DE.get(i);
		return g == null ? null : g.nombre;
	}
}
