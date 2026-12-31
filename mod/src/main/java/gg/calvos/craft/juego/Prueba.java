package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Lugares;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * El instrumento que se prueba en Musicalvos ({@link Instrumentos}): dura quince segundos o hasta salir del local, y vuelve solo a la tienda.
 * Lleva un sello que solo vale mientras dura: uno sin prueba en marcha no suena y desaparece. No sale de su casilla (ver {@link ObjetoBase#impide}).
 */
public final class Prueba {
	static final int DURA = 15 * 20;
	private static final String SELLO = "calvoscraft_prueba";
	/** Cuántos pueden probar a la vez, para que no sea un ruido. */
	private static final int A_LA_VEZ = 4;
	private static final float MENOS_FUERTE = 0.6F;
	private static final int REPASO = 20;

	private static final class Prestado {
		final Feria.Objeto objeto;
		final String sello;
		final int hasta;
		/** Hasta cuándo se ve la nota que ha tocado, que también dice los segundos. */
		int nota;

		Prestado(Feria.Objeto objeto, String sello, int hasta) {
			this.objeto = objeto;
			this.sello = sello;
			this.hasta = hasta;
		}
	}

	private static final Map<UUID, Prestado> EN_MARCHA = new HashMap<>();

	private Prueba() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static String sello(ItemStack i) {
		CustomData d = i.isEmpty() ? null : i.get(DataComponents.CUSTOM_DATA);
		return d == null ? "" : d.copyTag().getStringOr(SELLO, "");
	}

	public static boolean es(ItemStack i) {
		return !sello(i).isEmpty();
	}

	static boolean activa(ServerPlayer j) {
		return EN_MARCHA.containsKey(j.getUUID());
	}

	/** Si ese es el que está probando ahora. */
	static boolean vale(ServerPlayer j, ItemStack i) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		return p != null && p.sello.equals(sello(i));
	}

	static boolean dentro(ServerPlayer j) {
		return Lugares.enLocal(j, Instrumentos.LOCAL);
	}

	/** En la tienda se toca más bajo. */
	static float volumen(ServerPlayer j) {
		return activa(j) || dentro(j) ? MENOS_FUERTE : 1;
	}

	/** Lo que falta, para añadirlo a la nota que se lee sobre la barra de objetos. */
	static String queda(ServerPlayer j) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		if (p == null) {
			return "";
		}
		p.nota = ahora() + REPASO;
		return " &7· &e" + segundos(p) + " s";
	}

	/** Los tics que le quedan, o cero si no está probando ninguno. */
	static int faltan(ServerPlayer j) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		return p == null ? 0 : Math.max(1, p.hasta - ahora());
	}

	private static int segundos(Prestado p) {
		return Math.max(1, Math.ceilDiv(p.hasta - ahora(), 20));
	}

	/** @return por qué no puede, o null si ya lo tiene en la mano */
	static String empezar(ServerPlayer j, Feria.Objeto o) {
		if (!puede(j)) {
			return "Vuelve al modo supervivencia para probarlo.";
		}
		if (!dentro(j)) {
			return "Entra en la tienda para probarlo.";
		}
		if (!activa(j) && EN_MARCHA.size() >= A_LA_VEZ) {
			return "Hay " + A_LA_VEZ + " personas probando instrumentos. Espera unos segundos.";
		}
		devolver(j, false);
		Inventory i = j.getInventory();
		int hueco = i.getSelectedItem().isEmpty() ? i.getSelectedSlot() : -1;
		for (int n = 0; n < Inventory.getSelectionSize() && hueco < 0; n++) {
			hueco = i.getItem(n).isEmpty() ? n : -1;
		}
		if (hueco < 0) {
			return "Deja libre un hueco de la barra de objetos para probarlo.";
		}
		Prestado p = new Prestado(o, UUID.randomUUID().toString(), ahora() + DURA);
		ItemStack prestado = Feria.objeto(o);
		CustomData.update(DataComponents.CUSTOM_DATA, prestado, t -> t.putString(SELLO, p.sello));
		// Con un nombre puesto a mano, el libro de recetas no lo gasta como si fuera papel.
		prestado.set(DataComponents.CUSTOM_NAME, Texto.de(o.rareza().color + o.nombre() + " &7(prueba)").withStyle(s -> s.withItalic(false)));
		EN_MARCHA.put(j.getUUID(), p);
		i.setItem(hueco, prestado);
		i.setSelectedSlot(hueco);
		j.connection.send(new ClientboundSetHeldSlotPacket(hueco));
		return null;
	}

	/** Mientras crea, juega o mira, lleva otro inventario. */
	private static boolean puede(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && !j.isCreative() && Sesion.iniciada(j) && !Obra.activa(j) && !Juegos.juega(j);
	}

	/** Lo retira. @param avisa si se le dice, porque sigue ahí */
	private static void devolver(ServerPlayer j, boolean avisa) {
		Prestado p = EN_MARCHA.remove(j.getUUID());
		retirar(j);
		if (p == null || !avisa) {
			return;
		}
		j.level().playSound(null, j.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 0.8F);
		j.sendSystemMessage(Texto.de(""), true);
		var t = Texto.aviso("&fPrueba terminada: has devuelto el instrumento. ");
		j.sendSystemMessage(Feria.tiene(j.getUUID(), p.objeto) ? t : t.append(Texto.boton("&a[" + p.objeto.nombre() + ": ¤" + Texto.numero(Bazar.precio(p.objeto.clave())) + "]", "/instrumentos ver " + p.objeto.clave(), "&7Haz clic para verlo en la tienda")));
	}

	/** Quita de su inventario, del cursor y de las casillas de fabricar los que lleve. */
	private static void retirar(ServerPlayer j) {
		Inventory i = j.getInventory();
		boolean habia = false;
		for (int n = 0; n < i.getContainerSize(); n++) {
			if (es(i.getItem(n))) {
				i.setItem(n, ItemStack.EMPTY);
				habia = true;
			}
		}
		if (es(j.containerMenu.getCarried())) {
			j.containerMenu.setCarried(ItemStack.EMPTY);
			habia = true;
		}
		var fabrica = j.inventoryMenu.getCraftSlots();
		for (int n = 0; n < fabrica.getContainerSize(); n++) {
			if (es(fabrica.getItem(n))) {
				fabrica.setItem(n, ItemStack.EMPTY);
				habia = true;
			}
		}
		if (habia && j.connection != null) {
			(j.containerMenu instanceof InventoryMenu ? j.inventoryMenu : j.containerMenu).sendAllDataToRemote();
		}
	}

	/** Al entrar, por si el servidor se detuvo con una en marcha; y al salir, antes de guardar. */
	public static void limpiar(ServerPlayer j) {
		devolver(j, false);
	}

	public static void terminarTodas(MinecraftServer s) {
		s.getPlayerList().getPlayers().forEach(Prueba::limpiar);
	}

	/** Recién llegado a otro sitio. */
	public static void alViajar(ServerPlayer j) {
		if (activa(j) && !dentro(j)) {
			devolver(j, puede(j));
		}
	}

	public static void tick(MinecraftServer s) {
		int ahora = s.getTickCount();
		if (!EN_MARCHA.isEmpty()) {
			for (UUID id : new ArrayList<>(EN_MARCHA.keySet())) {
				ServerPlayer j = s.getPlayerList().getPlayer(id);
				Prestado p = EN_MARCHA.get(id);
				if (j == null) {
					EN_MARCHA.remove(id);
				} else if (!puede(j) || !dentro(j) || ahora >= p.hasta || !j.getInventory().contains(i -> p.sello.equals(sello(i)))) {
					devolver(j, puede(j));
				} else if ((p.hasta - ahora) % REPASO == 0 && ahora >= p.nota) {
					j.sendSystemMessage(Texto.de("&fClic derecho para tocar &7· &e" + segundos(p) + " s"), true);
				}
			}
		}
		if (ahora % REPASO == 0) {
			for (ServerPlayer j : List.copyOf(s.getPlayerList().getPlayers())) {
				if (!activa(j) && j.getInventory().contains(Prueba::es)) {
					retirar(j);
				}
			}
		}
	}
}
