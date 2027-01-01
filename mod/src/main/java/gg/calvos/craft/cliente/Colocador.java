package gg.calvos.craft.cliente;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Coloca los ingredientes de una receta con los mismos clics que daría el jugador. JEI lo hace de una vez, pero solo si
 * también está en el servidor, y en el nuestro no está: su botón no había funcionado nunca.
 */
public final class Colocador {
	/** Clics derechos que se dan, como mucho, para dejar la cantidad justa; a partir de ahí, se reparte arrastrando. */
	private static final int JUSTOS = 45;
	/** Repartos que salen, como mucho, de un solo montón. */
	private static final int REPARTOS = 8;

	private final AbstractContainerMenu menu;
	private final Player jugador;
	private final List<Slot> propias;

	private Colocador(AbstractContainerMenu menu, Player jugador, List<Slot> propias) {
		this.menu = menu;
		this.jugador = jugador;
		this.propias = propias;
	}

	/** @param lista de qué casilla sale cada ingrediente y en cuál va; @param muchas tantas veces como se pueda, y no una */
	public static void poner(AbstractContainerMenu menu, Player jugador, List<Slot> rejilla, List<Slot> propias, List<TransferOperation> lista, boolean muchas) {
		new Colocador(menu, jugador, propias).poner(rejilla, lista, muchas);
	}

	private void poner(List<Slot> rejilla, List<TransferOperation> lista, boolean muchas) {
		if (this.jugador.containerMenu != this.menu || !this.soltar()) {
			return;
		}
		// Antes de vaciar la cuadrícula: puede que parte de lo que hace falta ya esté en ella.
		List<Ingrediente> ingredientes = this.ingredientes(lista);
		for (Slot s : rejilla) {
			if (s.hasItem()) {
				this.clic(s.index, 0, ContainerInput.QUICK_MOVE);
			}
		}
		ingredientes.forEach(this::cambiar);
		if (rejilla.stream().anyMatch(s -> s.hasItem() && ingredientes.stream().noneMatch(i -> i.donde.containsKey(s) && i.es(s.getItem())))) {
			Recipiente.avisar(this.menu, "Inventario lleno: haz sitio y repítelo");
			return;
		}
		int veces = muchas ? this.veces(ingredientes) : 1;
		for (Ingrediente i : ingredientes) {
			this.repartir(i, veces);
		}
	}

	/** Un ingrediente, con las casillas en las que va y cuántos lleva cada una. */
	private record Ingrediente(ItemStack cual, Map<Slot, Integer> donde) {
		boolean es(ItemStack otro) {
			return ItemStack.isSameItemSameComponents(this.cual, otro);
		}
	}

	private List<Ingrediente> ingredientes(List<TransferOperation> lista) {
		List<Ingrediente> todos = new ArrayList<>();
		for (TransferOperation o : lista) {
			ItemStack cual = o.inventorySlot(this.menu).getItem();
			Slot donde = o.craftingSlot(this.menu);
			if (cual.isEmpty() || !donde.mayPlace(cual)) {
				continue;
			}
			Ingrediente suyo = todos.stream().filter(i -> i.es(cual)).findFirst().orElse(null);
			if (suyo == null) {
				todos.add(suyo = new Ingrediente(cual.copyWithCount(1), new LinkedHashMap<>()));
			}
			suyo.donde.merge(donde, o.count(), Integer::sum);
		}
		return todos;
	}

	/** Con el inventario lleno, lo que estorba en una casilla se cambia por el ingrediente, si hay un montón con la cantidad justa: tres pociones hechas por tres frascos de agua. */
	private void cambiar(Ingrediente i) {
		i.donde.forEach((s, cuantos) -> {
			if (s.hasItem() && !i.es(s.getItem())) {
				this.propias.stream().filter(o -> i.es(o.getItem()) && o.getItem().getCount() == cuantos && o.mayPlace(s.getItem())).findFirst().ifPresent(o -> {
					this.clic(o.index, 0, ContainerInput.PICKUP);
					this.clic(s.index, 0, ContainerInput.PICKUP);
					this.clic(o.index, 0, ContainerInput.PICKUP);
				});
			}
		});
	}

	/** Cuántas veces se puede hacer la receta con lo que lleva el jugador y lo que cabe en cada casilla. */
	private int veces(List<Ingrediente> ingredientes) {
		int veces = Integer.MAX_VALUE;
		for (Ingrediente i : ingredientes) {
			int hay = 0, hacen = 0;
			for (Slot s : this.propias) {
				hay += i.es(s.getItem()) ? s.getItem().getCount() : 0;
			}
			for (Map.Entry<Slot, Integer> d : i.donde.entrySet()) {
				hacen += d.getValue();
				veces = Math.min(veces, d.getKey().getMaxStackSize(i.cual) / d.getValue());
			}
			veces = Math.min(veces, hay / hacen);
		}
		return Math.clamp(veces, 1, 64);
	}

	private void repartir(Ingrediente i, int veces) {
		for (Slot origen : this.propias) {
			if (this.faltan(i, veces).isEmpty()) {
				return;
			}
			if (!i.es(origen.getItem()) || !origen.mayPickup(this.jugador)) {
				continue;
			}
			this.clic(origen.index, 0, ContainerInput.PICKUP);
			for (int n = 0; n < REPARTOS && !this.menu.getCarried().isEmpty(); n++) {
				Map<Slot, Integer> faltan = this.faltan(i, veces);
				if (faltan.isEmpty()) {
					break;
				}
				this.servir(faltan);
			}
			if (!this.menu.getCarried().isEmpty()) {
				this.clic(origen.index, 0, ContainerInput.PICKUP);
			}
		}
	}

	/** Lo que le falta a cada casilla de la receta. */
	private Map<Slot, Integer> faltan(Ingrediente i, int veces) {
		Map<Slot, Integer> faltan = new LinkedHashMap<>();
		i.donde.forEach((s, cuantos) -> {
			int n = cuantos * veces - s.getItem().getCount();
			if (n > 0 && (!s.hasItem() || i.es(s.getItem()))) {
				faltan.put(s, n);
			}
		});
		return faltan;
	}

	/** Reparte lo que hay en el cursor, con los menos clics posibles. */
	private void servir(Map<Slot, Integer> faltan) {
		int hay = this.menu.getCarried().getCount(), total = faltan.values().stream().mapToInt(Integer::intValue).sum();
		List<Slot> donde = faltan.keySet().stream().limit(hay).toList();
		int menos = donde.stream().mapToInt(faltan::get).min().orElse(1), cada = Math.min(menos, hay / donde.size());
		if (donde.size() == 1 && hay <= menos) {
			this.clic(donde.getFirst().index, 0, ContainerInput.PICKUP);
		} else if (hay / donde.size() > menos && total <= JUSTOS || cada * donde.size() <= donde.size() + 2) {
			for (Slot s : donde) {
				for (int n = 0; n < cada; n++) {
					this.clic(s.index, 1, ContainerInput.PICKUP);
				}
			}
		} else if (donde.size() == 1) {
			this.clic(donde.getFirst().index, 0, ContainerInput.PICKUP);
		} else {
			this.arrastrar(donde);
		}
	}

	/** Arrastra con el botón izquierdo por esas casillas: lo del cursor se reparte a partes iguales. */
	private void arrastrar(List<Slot> donde) {
		int boton = AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE;
		this.clic(AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_START, boton), ContainerInput.QUICK_CRAFT);
		for (Slot s : donde) {
			this.clic(s.index, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE, boton), ContainerInput.QUICK_CRAFT);
		}
		this.clic(AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_END, boton), ContainerInput.QUICK_CRAFT);
	}

	/** Deja lo que haya en el cursor en una casilla vacía. @return si el cursor queda libre */
	private boolean soltar() {
		if (!this.menu.getCarried().isEmpty()) {
			this.propias.stream().filter(s -> !s.hasItem() && s.mayPlace(this.menu.getCarried())).findFirst().ifPresent(s -> this.clic(s.index, 0, ContainerInput.PICKUP));
		}
		return this.menu.getCarried().isEmpty();
	}

	private void clic(int casilla, int boton, ContainerInput como) {
		Minecraft.getInstance().gameMode.handleContainerInput(this.menu.containerId, casilla, boton, como, this.jugador);
	}
}
