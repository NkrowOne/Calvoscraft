package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.CreativeModeTabsAccessor;
import gg.calvos.craft.red.MuestrarioPayload;
import gg.calvos.craft.red.MuestrarioPayload.Grupo;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Nuestras pestañas del modo creativo. Lo que llevan dentro lo envía el servidor (juego/Muestrario): hasta entonces no se ven. */
final class PestanasPropias {
	private static final List<CreativeModeTab> TODAS = new ArrayList<>();
	private static List<List<ItemStack>> llenas = List.of();

	private PestanasPropias() {
	}

	static void registrar() {
		for (Grupo g : Grupo.values()) {
			// Fabric las coloca por orden alfabético: el número las deja en el nuestro.
			CreativeModeTab t = FabricCreativeModeTab.builder().title(Component.literal(g.nombre)).icon(() -> icono(g.icono))
				.displayItems((como, van) -> de(g).forEach(i -> van.accept(i.copy()))).build();
			TODAS.add(Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "muestra_" + g.ordinal() + "_" + g.clave()), t));
		}
		PayloadTypeRegistry.clientboundPlay().register(MuestrarioPayload.TYPE, MuestrarioPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(MuestrarioPayload.TYPE, (m, contexto) -> llenar(m.grupos()));
		CalvosCraftCliente.alSalir(() -> llenar(List.of()));
	}

	private static void llenar(List<List<ItemStack>> con) {
		llenas = con;
		CreativeModeTabsAccessor.calvoscraft$olvidar(null);
	}

	private static List<ItemStack> de(Grupo g) {
		return g.ordinal() < llenas.size() ? llenas.get(g.ordinal()) : List.of();
	}

	static ItemStack icono(String cual) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(cual));
		return i;
	}

	static boolean es(CreativeModeTab t) {
		return TODAS.contains(t);
	}

	/** De qué grupo es; null, si no es nuestra. */
	static Grupo grupo(CreativeModeTab t) {
		int n = TODAS.indexOf(t);
		return n < 0 ? null : Grupo.values()[n];
	}

	/** La primera que tiene algo, o null. */
	static CreativeModeTab primera() {
		return TODAS.stream().filter(CreativeModeTab::shouldDisplay).findFirst().orElse(null);
	}
}
